/*
 * CallEngineVideo.kt
 * Inly Android · Services · Звонки
 *
 * Что делает: видео в движке звонка — создаёт видеосессию, когда разговор начался, передаёт ей сигналы сокета
 * (`video`, `sdp_*`, `ice`), управляет камерой (включить, выключить, сменить, фон), закрывает всё в конце звонка. Там,
 * где видео невозможно, звонок идёт со звуком, экран объясняет это.
 * Зачем: видео не должно ронять звонок, а звонок «Сове» и эхо видео не имеют (собеседник — сервер); звонок «Видео»
 * включает камеру сразу после ответа (ADR-0042/0043 iOS).
 * Связи: расширения LiveCallEngine; VideoCallSession, VideoMediaProvider, CallSignalClient; аналог на iOS —
 * CallEngine+Video.swift.
 */

package chat.inly.messenger.services.call

import chat.inly.messenger.core.logging.AppLog
import chat.inly.messenger.models.call.CallFailure
import chat.inly.messenger.models.call.CallRole
import chat.inly.messenger.services.backend.BackendError
import chat.inly.messenger.services.backend.BackendErrorCode
import chat.inly.messenger.services.backend.BackendResult
import chat.inly.messenger.services.call.video.CallVideoState
import chat.inly.messenger.services.call.video.VideoCallContext
import chat.inly.messenger.services.call.video.VideoCallSession
import chat.inly.messenger.services.call.video.VideoIceConfig
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch

/** Звонок с камерой с начала: заявка исходящего или входящий «Видео». */
private fun LiveCallEngine.startsWithVideo(): Boolean {
    // Состояние звонка.
    val state = mutableState.value
    return state.request?.video == true || state.incoming?.video == true
}

/** Звонок «Сове (проверка связи)» или эхо: собеседник — сервер, видео нет. */
private fun LiveCallEngine.isServerPeer(): Boolean = mutableState.value.isTest

/** В этом звонке видео вообще бывает: есть «железо» и собеседник не сервер. */
private fun LiveCallEngine.canHaveVideo(): Boolean = videoProvider != null && !isServerPeer()

/** Создаёт видеосессию, когда разговор начался; звонок «Видео» — сразу с камерой. */
internal fun LiveCallEngine.startVideoIfAvailable() {
    // Поставщик «железа» видео.
    val provider = videoProvider
    if (video != null || provider == null || isServerPeer()) return
    if (!provider.isSupported) {
        // Без libwebrtc голоса нет: звонок контакту невозможен (ADR-015).
        AppLog.note("звонок: WebRTC на этом телефоне недоступен")
        fail(CallFailure.Server("webrtc_unavailable", 0))
        return
    }
    // Звонок на сервере.
    val callId = ticket?.callId ?: mutableState.value.callId ?: return
    // Связь видеосессии с этим звонком.
    val context = VideoCallContext(
        isCaller = mutableState.value.role == CallRole.CALLER,
        send = { command -> relay?.send(command) },
        iceServers = { loadIce(callId) },
        cameraStarted = { videoCameraStarted() },
        mediaFailed = { fail(CallFailure.Server("ice_failed", 0)) },
    )
    val session = VideoCallSession(context, provider.create(context.isCaller), callScope)
    video = session
    callScope.launch { session.state.collect { value -> update { it.copy(video = value) } } }
    AppLog.note("звонок: видео доступно${if (startsWithVideo()) " — камера сразу" else ""}")
    session.setMicrophone(!mutableState.value.isMuted)
    session.start()
    if (startsWithVideo()) session.setCamera(true)
}

/** ICE-серверы звонка; `video_off` — сервер выключил видео: кнопка пропадает, звонок идёт. */
private suspend fun LiveCallEngine.loadIce(callId: String): VideoIceConfig? {
    // Ответ сервера с ICE-серверами.
    val result = backend.iceServers(callId)
    if (result is BackendResult.Success) return result.value
    // Сервер выключил видео (`503 video_off`).
    val off = ((result as? BackendResult.Failure)?.error as? BackendError.Http)?.code == BackendErrorCode.VIDEO_OFF
    AppLog.note("видео: ICE-серверы не получены${if (off) " (сервер выключил видео)" else ""}")
    if (off) video?.markUnavailable()
    return null
}

/** Камера включилась: «у уха» с видео неудобно — звук на «Динамик» (как в мессенджерах); системе — видеозвонок. */
private fun LiveCallEngine.videoCameraStarted() {
    // Состояние звонка сейчас.
    val current = mutableState.value
    if (current.route == CallRoute.EARPIECE || current.route == null) {
        applyControl(CallControl.SelectRoute(CallRoute.SPEAKER))
    }
}

/** Сигнал видео: сессии; без сессии (видео невозможно здесь) камера собеседника объясняется строкой. */
internal fun LiveCallEngine.handleVideoSignal(signal: CallSignal) {
    // Видеосессия звонка.
    val session = video
    if (session != null) return session.handle(signal)
    if (signal is CallSignal.Video && signal.on && canHaveVideo()) {
        update { it.copy(video = it.video.copy(unavailable = true, peerCameraOn = true)) }
    }
}

/** Видео после переподключения к серверу (`hello.video`): камера собеседника и транспорт. */
internal fun LiveCallEngine.restoreVideo(server: CallServerState) {
    if (!server.videoPeerOn) return
    handleVideoSignal(CallSignal.Video(server.videoPeerOn, server.videoTransport))
}

/** Управление камерой: включить или выключить, сменить, запрет, приложение ушло в фон или вернулось. */
internal fun LiveCallEngine.applyCameraControl(control: CallControl) {
    // Видеосессия звонка.
    val session = video ?: return
    when (control) {
        is CallControl.Camera -> session.setCamera(control.on)
        CallControl.SwitchCamera -> session.switchCamera()
        CallControl.CameraDenied -> session.cameraDenied()
        is CallControl.AppForeground -> session.appForeground(control.foreground)
        else -> Unit
    }
}

/** Закрывает видео (конец звонка). */
internal fun LiveCallEngine.stopVideo() {
    video?.close()
    video = null
    update { it.copy(video = CallVideoState()) }
}
