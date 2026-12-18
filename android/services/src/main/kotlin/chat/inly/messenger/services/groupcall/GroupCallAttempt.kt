/*
 * GroupCallAttempt.kt
 * Inly Android · Services · Групповые звонки
 *
 * Что делает: связывает отзыв доступа с одной попыткой входа, от запроса токена до подключения к комнате.
 * Зачем: group_call_ended может опередить ответ HTTP или прийти во время подключения к LiveKit (ERR-0168).
 * Связи: GroupCallManager передаёт сюда события и запускает подключение.
 */

package chat.inly.messenger.services.groupcall

import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/** Одна попытка входа. До ответа на start ещё неизвестно, какую комнату выбрал сервер. */
internal class GroupCallAttempt {
    /** Завершения, которые могли обогнать ответ на start или join. */
    private val ended = mutableSetOf<String>()

    /** Оповещение об изменении состава может опередить HTTP-ответ. */
    private val snapshots = mutableMapOf<String, GroupCallInfo>()

    /** После ответа сервера учитываем только свою комнату. */
    private var callId: String? = null

    /** Отмена соединения не затрагивает корутину экрана или системного звонка. */
    private var connection: Job? = null

    /** Сохраняем состав, пока неизвестен id начатого звонка. */
    @Synchronized
    fun observe(call: GroupCallInfo) {
        if (callId == null) snapshots[call.id] = call
    }

    /** Не заменять свежий кадр устаревшим составом или кадром до моего входа. */
    @Synchronized
    fun latest(join: GroupCallJoin): GroupCallInfo {
        // Если меня ещё нет в составе, кадр пришёл до обработки входа на сервере.
        val latest = snapshots[join.call.id]?.takeIf { memberOf(join.identity) in it.participants }
        snapshots.clear()
        return latest ?: join.call
    }

    /** Отменить только совпавшее подключение, не ожидая освобождения блокировки менеджера. */
    @Synchronized
    fun onEnded(id: String) {
        if (callId == null || callId == id) ended.add(id)
        if (callId == id) connection?.cancel()
    }

    /** Отзыв доступа отличаем от сетевой ошибки. */
    @Synchronized
    fun revoked(id: String): Boolean = id in ended

    /** Записываем начало синхронно с проверкой завершения. Сетевой вызов выполняем вне блокировки. */
    suspend fun connect(id: String, onStart: () -> Unit, open: suspend () -> Boolean): Boolean = coroutineScope {
        // Результат читаем только после завершения дочерней задачи.
        var connected = false
        // Даже если отзыв придёт между проверкой и запуском, отменённый job уже не стартует.
        val job = launch(start = CoroutineStart.LAZY) { connected = open() }
        synchronized(this@GroupCallAttempt) {
            callId = id
            if (id in ended) {
                job.cancel()
            } else {
                connection = job
                onStart()
            }
        }
        job.join()
        connected && !job.isCancelled
    }
}
