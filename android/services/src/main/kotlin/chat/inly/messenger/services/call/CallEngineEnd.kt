/*
 * CallEngineEnd.kt
 * Inly Android · Services · Звонки
 *
 * Что делает: начало и конец звонка в движке — чистое состояние нового звонка, конец (`finish`), отказ до разговора
 * (`fail`), отбой (`hangUp`), закрытие сокета, звука, видео и опросов (`cleanup`).
 * Зачем: звук останавливается раньше, чем система узнаёт о конце звонка (ERR-0205 iOS: иначе «Завершить» ждёт
 * выключения звуковой сессии и звонок висит в системе 9–15 с); отбой до билета (ответ на входящий ещё в пути)
 * отклоняет звонок на сервере сразу (ERR-0268 iOS: звонящему шли гудки, пока он не сбросил сам); длительность в конце
 * считается по сохранённой отметке (ERR-0217).
 * Связи: расширения LiveCallEngine; CallSystem, CallBackend, CallEnvironment.
 */

package chat.inly.messenger.services.call

import chat.inly.messenger.core.logging.AppLog
import chat.inly.messenger.models.call.CallEndReason
import chat.inly.messenger.models.call.CallFailure
import chat.inly.messenger.models.call.CallIncoming
import chat.inly.messenger.models.call.CallPhase
import chat.inly.messenger.models.call.CallRequest
import chat.inly.messenger.models.call.CallRole
import chat.inly.messenger.models.call.CallTarget
import chat.inly.messenger.services.audio.AudioInputPreference
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.plus

/** Новый звонок: чистое состояние, свои корутины, фаза «создаётся». */
internal fun LiveCallEngine.resetCall(role: CallRole, request: CallRequest? = null, incoming: CallIncoming? = null) {
    // Корутины этого звонка: отдельная ветка, чтобы конец закрыл всё живое разом.
    val job = SupervisorJob(scope.coroutineContext[Job])
    callJob = job
    callScope = scope + job
    ticket = null
    systemKey = null
    routePreference = AudioInputPreference.CALL
    mutableState.value = CallState(
        phase = CallPhase.Starting,
        role = role,
        serial = mutableState.value.serial + 1,
        request = request,
        incoming = incoming,
        peerContactId = (request?.target as? CallTarget.Contact)?.id ?: incoming?.contactId,
        isTest = incoming?.caller == CallIncoming.Caller.SOVA,
    )
}

/** Конец звонка: звук и реле закрыты, система знает, кошелёк обновится. [local] — положил я. */
internal fun LiveCallEngine.finish(reason: CallEndReason, local: Boolean = false) {
    // Состояние до конца; уже закончившийся звонок второй раз не заканчивается.
    val current = mutableState.value
    if (!current.phase.isLive) return
    AppLog.note("звонок: завершён (${reason.raw})")
    // Входящий от контакта, на который не ответили, — без экрана конца, как пропущенный.
    val unansweredIncoming = current.role == CallRole.CALLEE && current.answeredAtMillis == null
    mutableState.value = current.copy(
        phase = if (unansweredIncoming) CallPhase.Idle else CallPhase.Ended(reason),
        endedAtMillis = clock.nowMillis(),
        isOnHold = false,
        route = null,
    )
    // Система узнаёт о конце после остановки звука (ERR-0205).
    val key = systemKey
    cleanup()
    if (key != null) system.reportEnded(key, reason, local)
}

/** Отказ до начала разговора: причина в состоянии, звонок на сервере (если уже создан) закрывается. */
internal fun LiveCallEngine.fail(failure: CallFailure) {
    // Состояние до отказа.
    val current = mutableState.value
    AppLog.note("звонок: отказ $failure")
    // Звонок уже создан на сервере (например, не подключилось реле) — закрыть его там.
    ticket?.let { created -> scope.launch { backend.hangup(created.callId) } }
    // Отказ входящего без ответа показывается только при запрещённом микрофоне: иначе это «пропущенный».
    val quiet = current.role == CallRole.CALLEE && current.answeredAtMillis == null &&
        failure != CallFailure.MicrophoneDenied
    mutableState.value = current.copy(
        phase = if (quiet) CallPhase.Idle else CallPhase.Ended(CallEndReason.ERROR),
        failure = failure,
        endedAtMillis = clock.nowMillis(),
        isOnHold = false,
        route = null,
    )
    // Ключ звонка в системе: после очистки он уже не хранится.
    val key = systemKey
    cleanup()
    if (key != null) system.reportEnded(key, CallEndReason.ERROR, local = false)
}

/** Положить трубку, отменить до ответа или отклонить входящий. */
internal fun LiveCallEngine.hangUpCall() {
    // Состояние и билет: без билета ответ на входящий ещё в пути (ERR-0268 iOS).
    val current = mutableState.value
    if (current.phase == CallPhase.Incoming) return declineRinging()
    if (!current.phase.isLive) return
    // Звонок на сервере; нет билета — отбой пришёл до его получения.
    val callId = ticket?.callId
    if (callId == null) {
        // Звонящий слышит гудки, пока не сбросит сам, — отказ серверу сразу.
        val unanswered = current.incoming?.takeIf { current.role == CallRole.CALLEE }
        if (unanswered != null) scope.launch { backend.decline(unanswered.callId) }
        finish(CallEndReason.CANCELLED, local = true)
        return
    }
    relay?.send(CallCommand.Hangup)
    scope.launch { backend.hangup(callId) }
    // Разговор был: положил звонящий или вызываемый; иначе это отмена вызова.
    val spoken = current.phase == CallPhase.Active || current.phase == CallPhase.Reconnecting
    val spokenReason = if (current.role == CallRole.CALLER) CallEndReason.HANGUP_CALLER else CallEndReason.HANGUP_CALLEE
    finish(if (spoken) spokenReason else CallEndReason.CANCELLED, local = true)
}

/** Закрыть экран конца: «нет звонка». */
internal fun LiveCallEngine.closeEnded() {
    // Состояние: закрывается только экран конца.
    val current = mutableState.value
    if (current.phase !is CallPhase.Ended) return
    mutableState.value = CallState(serial = current.serial)
}

/** Закрывает всё живое звонка: опросы, звук, видео, сокет, корутины. Звук — первым. */
internal fun LiveCallEngine.cleanup() {
    incomingWatch?.cancel()
    incomingWatch = null
    reconnectWatch?.cancel()
    reconnectWatch = null
    stopMedia()
    stopVideo()
    relay?.let { client ->
        AppLog.note("звонок: сокет — принято ${client.signalsReceived} сигналов")
        client.close()
    }
    relay = null
    callJob?.cancel()
    callJob = null
    systemKey = null
}
