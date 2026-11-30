/*
 * CallEngineIncoming.kt
 * Inly Android · Services · Звонки
 *
 * Что делает: входящий звонок в движке — пуш сервера (экран ответа и системный звонок), «Ответить», «Отклонить»,
 * ответ по ссылке, открытой в приложении; пока звонит — раз в 2 с спрашивает сервер, не передумал ли звонящий.
 * Зачем: входящий во время другого звонка — «занято» без экрана; отбой между «Ответить» и ответом сервера отклоняет
 * звонок на сервере (ERR-0268 iOS); без микрофона звонок отклоняется, а пользователь получает объяснение.
 * Связи: расширения LiveCallEngine; CallIncoming (:models), CallBackend, CallSystem, CallEnvironment.
 */

package chat.inly.messenger.services.call

import chat.inly.messenger.core.logging.AppLog
import chat.inly.messenger.models.call.CallEndReason
import chat.inly.messenger.models.call.CallFailure
import chat.inly.messenger.models.call.CallIncoming
import chat.inly.messenger.models.call.CallPhase
import chat.inly.messenger.models.call.CallRole
import chat.inly.messenger.services.backend.BackendResult
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Сколько символов id звонка попадает в журнал. */
private const val ID_PREFIX = 8

/** Входящий из пуша: экран ответа и системный звонок; занятому телефону — «занято». */
internal fun LiveCallEngine.acceptIncoming(incoming: CallIncoming) {
    if (mutableState.value.phase.isLive) {
        // Уже идёт звонок: сервер узнаёт отказ, звонящему — «занято»; экрана нет.
        AppLog.note("звонок: входящий ${incoming.callId.take(ID_PREFIX)} во время звонка — занято")
        scope.launch { backend.decline(incoming.callId) }
        return
    }
    resetCall(CallRole.CALLEE, incoming = incoming)
    update { it.copy(phase = CallPhase.Incoming) }
    AppLog.note("звонок: входящий ${incoming.callId.take(ID_PREFIX)}")
    // Имя собеседника из локальной метки контакта; системе — вызов с ключом звонка.
    val name = env.peerName(incoming.contactId, incoming.caller == CallIncoming.Caller.SOVA)
    if (system.reportIncoming(incoming.callId, name, incoming.video)) systemKey = incoming.callId
    watchIncoming(incoming.callId)
}

/** «Ответить» на входящий (экран, уведомление, гарнитура, система). */
internal suspend fun LiveCallEngine.answerRinging(): Boolean {
    // Входящий, который звонит.
    val ringing = mutableState.value.incoming ?: return false
    if (mutableState.value.phase != CallPhase.Incoming) return false
    incomingWatch?.cancel()
    incomingWatch = null
    update { it.copy(phase = CallPhase.Starting) }
    return connectAnswer(ringing.callId)
}

/**
 * Входящий принят на другом устройстве (кадр канала `call_answered_elsewhere`, C-0040):
 * гаснет сразу, без экрана конца.
 */
internal fun LiveCallEngine.endAnsweredElsewhere(callId: String) {
    val ringing = mutableState.value.incoming ?: return
    if (ringing.callId != callId || mutableState.value.phase != CallPhase.Incoming) return
    AppLog.note("звонок: входящий ${callId.take(ID_PREFIX)} принят на другом устройстве")
    incomingWatch?.cancel()
    incomingWatch = null
    finish(CallEndReason.ANSWERED_ELSEWHERE)
    dismissEnded()
}

/** «Отклонить» входящий: сервер получает `decline`, звонящий слышит «отклонил». */
internal fun LiveCallEngine.declineRinging() {
    // Входящий, который звонит.
    val ringing = mutableState.value.incoming ?: return
    if (mutableState.value.phase != CallPhase.Incoming) return
    AppLog.note("звонок: входящий ${ringing.callId.take(ID_PREFIX)} отклонён")
    scope.launch { backend.decline(ringing.callId) }
    finish(CallEndReason.DECLINED, local = true)
}

/** Ответ на ссылку-звонок, открытую в приложении: звонок виден системе, как исходящий. */
internal suspend fun LiveCallEngine.answerLinkCall(callId: String, peerName: String?) {
    if (mutableState.value.phase.isLive) return
    resetCall(CallRole.CALLEE_BY_LINK)
    update { it.copy(callId = callId, linkCallerName = peerName) }
    // Имя на экране системы: метка контакта, «Сова» или «Inly».
    val name = peerName ?: env.peerName(null, false)
    if (system.reportOutgoing(callId, name)) systemKey = callId
    connectAnswer(callId)
}

/** Ответ серверу и реле: микрофон — до ответа; `false` — не вышло (причина уже записана). */
internal suspend fun LiveCallEngine.connectAnswer(callId: String): Boolean {
    if (!env.microphoneGranted()) {
        backend.decline(callId)
        fail(CallFailure.MicrophoneDenied)
        return false
    }
    // Адрес реле и токен: ответ сервера, пока трубку не положили.
    val (url, token) = answerOnServer(callId) ?: return false
    ticket = CallTicket(callId, "ringing", url)
    update { it.copy(callId = callId) }
    AppLog.note("звонок: отвечаю ${callId.take(ID_PREFIX)}")
    connectSignal(url, token)
    update { it.copy(phase = CallPhase.Ringing) }
    return true
}

/** Ответ серверу; `null` — отказ или трубку положили, пока шёл ответ (ERR-0268 iOS). */
private suspend fun LiveCallEngine.answerOnServer(callId: String): Pair<String, String>? {
    // Ответ сервера: адрес реле или отказ (отбой во время ответа — экран ошибки поверх завершённого звонка не нужен).
    val answered = backend.answer(callId)
    if (answered is BackendResult.Failure) return refuseAnswer(callId, answered.error.toCallFailure())
    // Адрес реле из ответа.
    val url = (answered as BackendResult.Success).value
    // Трубку положили, пока шёл ответ: сервер уже принял его — закрыть звонок и там.
    if (!mutableState.value.phase.isLive) {
        backend.hangup(callId)
        return null
    }
    return routeWithToken(callId, url)
}

/** Токен устройства к адресу реле; звонок мог кончиться, пока токен получали. */
private suspend fun LiveCallEngine.routeWithToken(callId: String, url: String): Pair<String, String>? {
    // Токен устройства для подпротокола реле.
    val tokenResult = backend.relayToken()
    if (tokenResult is BackendResult.Failure) return refuseAnswer(callId, tokenResult.error.toCallFailure())
    return if (mutableState.value.phase.isLive) url to (tokenResult as BackendResult.Success).value else null
}

/** Отказ ответа: звонок, если он ещё жив, кончается с причиной; результат — всегда `null`. */
private fun LiveCallEngine.refuseAnswer(callId: String, failure: CallFailure): Pair<String, String>? {
    AppLog.note("звонок: ответ ${callId.take(ID_PREFIX)} не удался")
    if (mutableState.value.phase.isLive) fail(failure)
    return null
}

/** Пока входящий звонит: раз в 2 с — состояние сервера; звонящий передумал или время вышло — конец (как пропущенный).
 * */
internal fun LiveCallEngine.watchIncoming(callId: String) {
    incomingWatch?.cancel()
    incomingWatch = callScope.launch {
        while (true) {
            delay(CallTuning.POLL_MILLIS)
            if (mutableState.value.phase != CallPhase.Incoming) return@launch
            // Состояние на сервере (ошибка сети — спросить в следующий раз).
            val result = backend.state(callId) as? BackendResult.Success ?: continue
            if (result.value.isOver) {
                AppLog.note("звонок: входящий ${callId.take(ID_PREFIX)} закончился до ответа (${result.value.reason})")
                finish(result.value.endReason)
                // Ответили на другом устройстве учётной записи (C-0040): экран конца здесь не нужен.
                if (result.value.endReason == CallEndReason.ANSWERED_ELSEWHERE) dismissEnded()
                return@launch
            }
        }
    }
}
