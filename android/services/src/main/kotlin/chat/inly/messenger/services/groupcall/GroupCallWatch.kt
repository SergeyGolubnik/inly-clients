/*
 * GroupCallWatch.kt
 * Inly Android · Services · Групповые звонки
 *
 * Что делает: идущие звонки групп без входа в них: id группы → звонок; кадры `group_call` / `group_call_ended`
 * обновляют карту, `refresh` спрашивает сервер (`GET /v1/groups/{id}/calls/active`) при открытии чата группы.
 * Зачем: десктоп (`linked`) в звонок не входит (protocol/group-calls.md), но показывает плашку «Идёт звонок — ответьте
 * с телефона» (C-0071 Ф7); класс без LiveKit — компилируется и на десктопе.
 * Связи: GroupCallsBackend (`active`), DeviceChannelEvent (кадры), DesktopGraph (подписка на кадры), AppState десктопа.
 */

package chat.inly.messenger.services.groupcall

import chat.inly.messenger.services.backend.BackendResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** Идущие звонки групп (только наблюдение). */
internal class GroupCallWatch(private val backend: GroupCallsBackend) {
    private val mutableActive = MutableStateFlow<Map<String, GroupCallInfo>>(emptyMap())

    /** id группы (нижним регистром) → идущий звонок. */
    val active: StateFlow<Map<String, GroupCallInfo>> = mutableActive.asStateFlow()

    /** Спросить сервер об идущем звонке группы; отказ сети — карта как была. */
    suspend fun refresh(groupId: String) {
        val key = groupId.lowercase()
        val result = backend.active(key) as? BackendResult.Success ?: return
        val call = result.value
        mutableActive.update { if (call == null || call.ended) it - key else it + (key to call) }
    }

    /** Кадр `group_call`: звонок начался или сменился состав. */
    fun onCall(call: GroupCallInfo) {
        if (call.ended) return onEnded(call.groupId, call.id)
        mutableActive.update { it + (call.groupId.lowercase() to call) }
    }

    /** Кадр `group_call_ended`: звонок закончился (другой звонок той же группы не трогаем). */
    fun onEnded(groupId: String, callId: String) {
        val key = groupId.lowercase()
        mutableActive.update { if (it[key]?.id == callId) it - key else it }
    }
}
