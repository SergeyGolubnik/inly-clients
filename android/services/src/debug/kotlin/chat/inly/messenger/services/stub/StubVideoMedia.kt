/*
 * StubVideoMedia.kt
 * Inly Android · Services · Отладка · Сервер-заглушка
 *
 * Что делает: «железо» видеозвонка для эмулятора без камеры и сети: своя «камера» и «собеседник» — живые кадры-
 * заглушки (StubFrameGenerator) на настоящих экранах `SurfaceViewRenderer`; peer connection — StubVideoPeerLink.
 * Зачем: `--ez stubBackend true` — видеозвонок, экран с видео, переключение камеры и «видео недоступно» проверяются
 * на эмуляторе (блок G паритета).
 * Связи: создаёт StubVideoMediaProvider; пользуется VideoCallSession.
 */

package chat.inly.messenger.services.stub

import android.os.Handler
import android.os.Looper
import chat.inly.messenger.services.call.video.CallVideoSurface
import chat.inly.messenger.services.call.video.VideoIceConfig
import chat.inly.messenger.services.call.video.VideoMedia
import chat.inly.messenger.services.call.video.VideoPeerLink
import chat.inly.messenger.services.call.video.VideoPeerListener
import chat.inly.messenger.services.call.video.webrtc.WebRtcVideoSurface
import org.webrtc.EglBase
import org.webrtc.VideoFrame
import org.webrtc.VideoSink

/** «Железо» видео-заглушки. */
internal class StubVideoMedia : VideoMedia {
    /** Главный поток. */
    private val main = Handler(Looper.getMainLooper())

    /** Общий контекст OpenGL экранов. */
    private val egl: EglBase = EglBase.create()

    /** Экран собеседника. */
    private val remoteSurface = WebRtcVideoSurface(egl, mirror = false)

    /** Экран своей камеры. */
    private val localSurface = WebRtcVideoSurface(egl, mirror = true, overlay = true)

    /** Кадр собеседника уже был после очистки экрана. */
    @Volatile
    private var remoteSeen = false

    /** Приёмник кадров собеседника: рисует и отмечает первый кадр. */
    private val remoteSink = VideoSink { frame: VideoFrame ->
        remoteSurface.onFrame(frame)
        if (!remoteSeen) {
            remoteSeen = true
            main.post { onRemoteFrame?.invoke() }
        }
    }

    /** «Камера»: зелёно-голубой фон. */
    private val cameraFrames = StubFrameGenerator(localSurface, chromaU = CAMERA_U, chromaV = CAMERA_V)

    /** «Собеседник»: тёплый фон. */
    private val peerFrames = StubFrameGenerator(remoteSink, chromaU = PEER_U, chromaV = PEER_V)

    /** Экран собеседника. */
    override val remote: CallVideoSurface = remoteSurface

    /** Экран своей камеры. */
    override val local: CallVideoSurface = localSurface

    /** Первый кадр собеседника показан. */
    override var onRemoteFrame: (() -> Unit)? = null

    /** Камера «разрешена» — системное разрешение спрашивает экран. */
    override fun cameraAllowed(): Boolean = true

    /** «Камера» включается. */
    override suspend fun startCamera(front: Boolean): Boolean {
        localSurface.mirror = front
        cameraFrames.start()
        return true
    }

    /** «Камера» выключается. */
    override fun stopCamera() {
        cameraFrames.stop()
    }

    /** Маршрут кадров заглушке не нужен: кадры идут всегда. */
    override fun routeLocal(sending: Boolean) = Unit

    /** Peer connection-заглушка; «собеседник» шлёт кадры после соединения. */
    override suspend fun openPeer(ice: VideoIceConfig, listener: VideoPeerListener): VideoPeerLink =
        StubVideoPeerLink(listener) { peerFrames.start() }

    /** Следующий кадр собеседника снова считается первым. */
    override fun clearRemote() {
        remoteSeen = false
    }

    /** Закрывает кадры и OpenGL. */
    override fun close() {
        cameraFrames.release()
        peerFrames.release()
        main.postDelayed({ egl.release() }, EGL_RELEASE_DELAY_MILLIS)
    }

    /** Цвета и сроки заглушки. */
    private companion object {
        /** Фон «камеры»: U. */
        const val CAMERA_U = 150

        /** Фон «камеры»: V. */
        const val CAMERA_V = 100

        /** Фон «собеседника»: U. */
        const val PEER_U = 100

        /** Фон «собеседника»: V. */
        const val PEER_V = 170

        /** Через сколько освободить OpenGL, мс. */
        const val EGL_RELEASE_DELAY_MILLIS = 1_000L
    }
}
