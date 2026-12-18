/*
 * GroupCallWatch.kt
 * Inly Android · Services · Групповые звонки
 *
 * Что делает: идущие звонки групп без входа в них: id группы → звонок; кадры `group_call` / `group_call_ended`
 * обновляют карту, `refresh` сверяет её с сервером при открытии группы, переподключении и пока видна плашка.
 * Зачем: десктоп (`linked`) в звонок не входит (protocol/group-calls.md), но показывает плашку «Идёт звонок — ответьте
 * с телефона» (C-0071 Ф7); класс без LiveKit — компилируется и на десктопе.
 * Связи: GroupCallsBackend (`active`), DeviceChannelEvent (кадры), DesktopGraph (подписка на кадры), AppState десктопа.
 */

package chat.inly.messenger.services.groupcall

import chat.inly.messenger.services.backend.BackendResult
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive

/**
 * Наблюдение за групповыми звонками со связанного устройства.
 * @property backend источник состояния комнаты при открытии чата и восстановлении связи.
 */
internal class GroupCallWatch(private val backend: GroupCallsBackend) {
    /** Запоздалый ответ после события сокета не считается сбоем сети. */
    private enum class Result { APPLIED, SUPERSEDED, FAILED }

    /** Во время одного запроса может завершиться предыдущий звонок той же группы. */
    private class Refresh {
        /** Завершения, которые могли ещё не попасть в ответ сервера. */
        val endedIds = mutableSetOf<String>()
    }

    /** Последний незавершённый запрос каждой группы. */
    private val pending = mutableMapOf<String, Refresh>()

    /** Каждое подключение может следовать за пропущенными кадрами. */
    private val connection = MutableStateFlow(0L)

    /** Текущие звонки по группам. */
    private val mutableActive = MutableStateFlow<Map<String, GroupCallInfo>>(emptyMap())

    /** id группы (нижним регистром) → идущий звонок. */
    val active: StateFlow<Map<String, GroupCallInfo>> = mutableActive.asStateFlow()

    /** Канал устройства снова доступен. */
    fun onConnected() {
        connection.update { it + 1 }
    }

    /** После отзыва ответ на старый запрос не должен вернуть комнату даже при повторном вступлении. */
    fun forget(groupId: String) {
        // Идентификаторы в карте и в очереди запросов нормализованы.
        val key = groupId.lowercase()
        synchronized(pending) {
            pending.remove(key)
            mutableActive.update { it - key }
        }
    }

    /** Сверять только открытую группу. Закрытие чата отменяет её запрос. */
    suspend fun watchSelection(groupIds: Flow<String?>) {
        combine(groupIds, connection) { groupId, _ -> groupId }
            .collectLatest { groupId -> groupId?.let { watchOpenGroup(it.lowercase()) } }
    }

    /** Если канал пропустил изменение состава или конец звонка, восстанавливаем плашку через Inly. */
    private suspend fun watchOpenGroup(key: String) {
        refresh(key)
        // Повторный сбой относится только к той же комнате. В группе уже мог начаться новый звонок.
        var unconfirmed: String? = null
        while (currentCoroutineContext().isActive) {
            if (unconfirmed == null) active.first { key in it }
            delay(RECHECK_MS)
            // После скрытия неподтверждённой плашки продолжаем сверку до первого ответа или смены чата.
            val id = active.value[key]?.id
            if (unconfirmed != null || id != null) {
                // Только повторный отказ по этой комнате скрывает плашку, одиночный сбой её сохраняет.
                val result = fetch(key, unconfirmed)
                unconfirmed = if (result == Result.FAILED) id ?: unconfirmed else null
            }
        }
    }

    /** Спросить сервер об идущем звонке группы. true — применён свежий ответ. */
    suspend fun refresh(groupId: String): Boolean = fetch(groupId.lowercase(), null) == Result.APPLIED

    /** Разовый запрос и периодические сверки используют одну защиту от устаревших снимков. */
    private suspend fun fetch(key: String, unconfirmed: String?): Result {
        // Регистрируем запрос даже для группы без плашки.
        val request = Refresh()
        synchronized(pending) { pending[key] = request }
        try {
            // Сеть вне блокировки. Новая сверка или кадр с составом отменяет старый снимок.
            val result = backend.active(key)
            synchronized(pending) {
                if (pending[key] !== request) return Result.SUPERSEDED
                if (result !is BackendResult.Success) {
                    if (unconfirmed != null && active.value[key]?.id == unconfirmed) mutableActive.update { it - key }
                    return Result.FAILED
                }
                // Завершение относится к конкретной комнате, в группе уже могла появиться другая.
                val call = result.value?.takeUnless { it.ended || it.id in request.endedIds }
                mutableActive.update { if (call == null) it - key else it + (key to call) }
                return Result.APPLIED
            }
        } finally {
            synchronized(pending) { pending.remove(key, request) }
        }
    }

    /** Кадр `group_call`: звонок начался или сменился состав. */
    fun onCall(call: GroupCallInfo) {
        if (call.ended) return onEnded(call.groupId, call.id)
        // Обновление состава делает снимок своей группы устаревшим.
        val key = call.groupId.lowercase()
        synchronized(pending) {
            pending.remove(key)
            mutableActive.update { it + (key to call) }
        }
    }

    /** Кадр `group_call_ended`: звонок закончился (другой звонок той же группы не трогаем). */
    fun onEnded(groupId: String, callId: String) {
        // Идентификатор группы может прийти в другом регистре.
        val key = groupId.lowercase()
        synchronized(pending) {
            pending[key]?.endedIds?.add(callId)
            mutableActive.update { if (it[key]?.id == callId) it - key else it }
        }
    }

    /** Период сверки для связанного компьютера. */
    private companion object {
        /** Пауза между завершением сверки видимой плашки и следующим запросом. */
        const val RECHECK_MS = 5_000L
    }
}
