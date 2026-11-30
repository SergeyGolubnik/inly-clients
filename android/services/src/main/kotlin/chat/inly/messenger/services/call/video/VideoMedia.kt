/*
 * VideoMedia.kt
 * Inly Android · Services · Видеозвонок
 *
 * Что делает: описывает всё «железное», что нужно видеосессии: камера, peer connection WebRTC, экраны.
 * Peer connection — отдельный интерфейс VideoPeerLink.
 * Зачем: логика сессии (предложение и ответ, ICE) проверяется юнит-тестами на фейке без libwebrtc и камеры; боевая
 * реализация — WebRtcVideoMedia, на эмуляторе — заглушка со своими кадрами.
 * Связи: реализуют WebRtcVideoMedia, StubVideoMedia (debug), FakeVideoMedia (тесты); пользуется VideoCallSession.
 */

package chat.inly.messenger.services.call.video

/** Железо видео звонка. */
internal interface VideoMedia {
    /** Экран видео собеседника. */
    val remote: CallVideoSurface

    /** Экран своей камеры. */
    val local: CallVideoSurface

    /** Первый кадр собеседника показан. */
    var onRemoteFrame: (() -> Unit)?

    /** Разрешение камеры выдано. */
    fun cameraAllowed(): Boolean

    /** Включает камеру ([front] — фронтальная); `false` — камера не открылась. */
    suspend fun startCamera(front: Boolean): Boolean

    /** Выключает камеру. */
    fun stopCamera()

    /** Куда идут кадры камеры: в peer connection ([sending] `true`) или никуда. */
    fun routeLocal(sending: Boolean)

    /** Новый peer connection; `null` — не создан. */
    suspend fun openPeer(ice: VideoIceConfig, listener: VideoPeerListener): VideoPeerLink?

    /** Очищает экран собеседника (камера выключена). */
    fun clearRemote()

    /** Закрывает всё: камеру, peer connection, экраны. */
    fun close()
}
