/*
 * CallVideoState.kt
 * Inly Android · Services · Видеозвонок
 *
 * Что делает: состояние видео идущего звонка для экрана: возможно ли видео, моя камера, камера собеседника, идут ли
 * его кадры, какая камера, запрещена ли, чем идёт видео.
 * Зачем: экран не знает про WebRTC и MediaCodec — только про эти поля (как CallVideoControlling на iOS).
 * Связи: отдаёт VideoCallSession; входит в CallState; читает CallViewModel.
 */

package chat.inly.messenger.services.call.video

/**
 * Состояние видео звонка.
 *
 * @property available видео в этом звонке возможно (сессия создана): кнопка «Видео» показывается.
 * @property unavailable видео в этом звонке невозможно здесь (нет камеры или кодека, сервер выключил видео):
 * звонок идёт со звуком, экран объясняет это строкой (по аналогии ADR-0026 iOS).
 * @property cameraOn моя камера включена.
 * @property peerCameraOn камера собеседника включена (по его сообщению `video`).
 * @property hasPeerVideo кадры собеседника идут: его видео можно показывать.
 * @property usesFrontCamera своя камера — фронтальная.
 * @property cameraDenied камера запрещена: нужна «Открыть настройки».
 * @property transport чем идёт видео: WebRTC или наше реле.
 * @property failed видео не соединилось ни напрямую, ни через реле: звонок идёт со звуком.
 */
public data class CallVideoState(
    val available: Boolean = false,
    val unavailable: Boolean = false,
    val cameraOn: Boolean = false,
    val peerCameraOn: Boolean = false,
    val hasPeerVideo: Boolean = false,
    val usesFrontCamera: Boolean = true,
    val cameraDenied: Boolean = false,
    val transport: VideoTransport = VideoTransport.WEBRTC,
    val failed: Boolean = false,
) {
    /** Кому-то из двоих видео включено: экран показывает видео, а не аватар. */
    public val isVideoCall: Boolean
        get() = cameraOn || peerCameraOn
}
