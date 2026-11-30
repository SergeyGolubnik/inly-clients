/*
 * CallEngineSignal.kt
 * Inly Android · Services · Звонки
 *
 * Что делает: сокет звонка в движке — подключение с токеном устройства, сигналы сервера (состояние, собеседник на
 * связи или на удержании, предупреждения о конце), обрыв и восстановление сокета.
 * Зачем: переходы ведёт сервер, движок только отражает их; конец звонка не зависит от одного кадра сокета: пока связь
 * восстанавливается, раз в 2 с спрашивается состояние звонка — последний `state` мог потеряться вместе с сокетом
 * (ERR-0203 iOS: гость нажал «Завершить», а приложение осталось в звонке).
 * Связи: расширения LiveCallEngine; CallSignalClient, CallSignal, CallBackend. По сокету идёт только сигналинг:
 * звук и видео — в WebRTC (ADR-015, ADR-033).
 */

package chat.inly.messenger.services.call

import chat.inly.messenger.core.logging.AppLog
import chat.inly.messenger.models.call.CallEndReason
import chat.inly.messenger.models.call.CallPhase
import chat.inly.messenger.services.backend.BackendResult
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Код закрытия сокета «звонок закончен». */
private const val CODE_CALL_ENDED = 4004

/** Подключает сокет звонка: новый сокет, обработчик сигналов, слежение за связью. */
internal fun LiveCallEngine.connectSignal(url: String, token: String) {
    // Клиент сокета этого звонка: события приходят в область звонка по одному.
    val client = CallSignalClient(signalTransport(), callScope, clock)
    client.onSignal = { signal -> handleSignal(signal) }
    relay = client
    callScope.launch { client.link.collect { link -> linkChanged(link) } }
    client.connect(url, token)
}

/** Сигнал сервера. */
internal fun LiveCallEngine.handleSignal(signal: CallSignal) {
    when (signal) {
        is CallSignal.Hello -> {
            applyServerState(signal.state)
            restoreVideo(signal.state)
        }
        is CallSignal.State -> applyServerState(signal.state)
        is CallSignal.PeerJoined -> update { it.copy(peerConnected = true) }
        CallSignal.PeerDegraded -> update { it.copy(peerConnected = false) }
        is CallSignal.PeerHold -> update { it.copy(peerOnHold = signal.on) }
        is CallSignal.Warning -> update { it.copy(warning = signal.toWarning()) }
        is CallSignal.Error -> AppLog.note("звонок: ошибка сервера ${signal.code}")
        is CallSignal.PeerMute -> Unit
        is CallSignal.Video, is CallSignal.SdpOffer, is CallSignal.SdpAnswer, is CallSignal.Ice, CallSignal.Keyframe ->
            handleVideoSignal(signal)
    }
}

/** Предупреждение состояния из сигнала сервера. */
private fun CallSignal.Warning.toWarning(): CallWarning = CallWarning(
    kind = CallWarning.Kind.LIMIT,
    secondsLeft = secondsLeft,
)

/** Состояние сервера → фаза: звонит, идёт разговор, закончен. */
internal fun LiveCallEngine.applyServerState(server: CallServerState) {
    when {
        server.isRinging -> update { if (it.phase == CallPhase.Starting) it.copy(phase = CallPhase.Ringing) else it }
        server.state == CallServerState.STATE_ACTIVE -> {
            if (mutableState.value.answeredAtMillis == null) activateCall()
        }
        server.isOver -> finish(server.endReason)
    }
}

/** Соединение с сервером изменилось: обрыв — «связь восстанавливается», отказ — конец звонка. */
internal fun LiveCallEngine.linkChanged(link: CallSignalLink) {
    // Фаза сейчас: обрыв и возвращение важны только в разговоре.
    val phase = mutableState.value.phase
    when {
        link == CallSignalLink.Reconnecting && phase == CallPhase.Active -> {
            update { it.copy(phase = CallPhase.Reconnecting) }
            watchWhileReconnecting()
        }
        link == CallSignalLink.Open && phase == CallPhase.Reconnecting -> {
            reconnectWatch?.cancel()
            update { it.copy(phase = CallPhase.Active) }
            video?.relayRestored()
        }
        link is CallSignalLink.Refused && phase.isLive -> relayRefused(link.code)
    }
}

/** Сервер закрыл реле (или время восстановления вышло): причину конца узнаём у сервера, иначе — потеря связи. */
private fun LiveCallEngine.relayRefused(code: Int) {
    if (code != CODE_CALL_ENDED) return finish(CallEndReason.LOST_CONNECTION)
    // «Звонок закончен»: настоящую причину знает сервер; не ответил — просто ошибка.
    val callId = ticket?.callId ?: return finish(CallEndReason.ERROR)
    scope.launch {
        // Состояние на сервере (ошибка сети — спросить в следующий раз).
        val result = backend.state(callId)
        // Причина конца у сервера; нет ответа или звонок ещё не кончен — просто ошибка.
        val known = (result as? BackendResult.Success)?.value?.takeIf { it.isOver }
        finish(known?.endReason ?: CallEndReason.ERROR)
    }
}

/** Пока связь восстанавливается — раз в 2 с состояние звонка у сервера: ушёл ли собеседник, пока сокет не работал. */
internal fun LiveCallEngine.watchWhileReconnecting() {
    // Звонок на сервере; без билета проверять нечего.
    val callId = ticket?.callId ?: return
    reconnectWatch?.cancel()
    reconnectWatch = callScope.launch {
        while (true) {
            delay(CallTuning.POLL_MILLIS)
            if (mutableState.value.phase != CallPhase.Reconnecting) return@launch
            // Состояние на сервере (ошибка сети — спросить в следующий раз).
            val result = backend.state(callId) as? BackendResult.Success ?: continue
            if (result.value.isOver) {
                AppLog.note("звонок: пока связь восстанавливалась, звонок закончился (${result.value.reason})")
                finish(result.value.endReason)
                return@launch
            }
        }
    }
}

/** Меняет состояние звонка. */
internal inline fun LiveCallEngine.update(transform: (CallState) -> CallState) {
    mutableState.value = transform(mutableState.value)
}
