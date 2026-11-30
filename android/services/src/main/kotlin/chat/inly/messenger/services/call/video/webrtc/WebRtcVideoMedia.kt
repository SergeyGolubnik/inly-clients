/*
 * WebRtcVideoMedia.kt
 * Inly Android · Services · Видеозвонок · WebRTC
 *
 * Что делает: боевое «железо» видеозвонка: камера (CameraX), peer connection libwebrtc, два экрана. Один захват камеры
 * питает превью и peer connection — идёт ли видео, решает сессия.
 * Зачем: VideoCallSession (логика) отделена от libwebrtc и проверяется на фейке; здесь — только проводка и жизненный
 * цикл (OpenGL, фабрика).
 * Связи: создаёт ServicesGraph (через VideoMediaFactory); пользуется VideoCallSession; детали — WebRtcPeerLink,
 * CameraXFrameSource, WebRtcVideoSurface.
 */

package chat.inly.messenger.services.call.video.webrtc

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Handler
import android.os.Looper
import chat.inly.messenger.core.logging.AppLog
import chat.inly.messenger.services.call.video.CallVideoSurface
import chat.inly.messenger.services.call.video.VideoIceConfig
import chat.inly.messenger.services.call.video.VideoMedia
import chat.inly.messenger.services.call.video.VideoPeerLink
import chat.inly.messenger.services.call.video.VideoPeerListener
import org.webrtc.DefaultVideoDecoderFactory
import org.webrtc.DefaultVideoEncoderFactory
import org.webrtc.EglBase
import org.webrtc.PeerConnectionFactory
import org.webrtc.VideoFrame
import org.webrtc.VideoSink
import org.webrtc.audio.JavaAudioDeviceModule

/**
 * Железо видеозвонка на libwebrtc.
 *
 * @property context контекст приложения.
 * @property isCaller этот телефон — звонящий.
 */
internal class WebRtcVideoMedia(private val context: Context, private val isCaller: Boolean) : VideoMedia {
    /** Главный поток: колбэки потоков камеры и кодека возвращаются сюда. */
    private val main = Handler(Looper.getMainLooper())

    /** Общий контекст OpenGL экранов и кодеков libwebrtc. */
    private val egl: EglBase = EglBase.create()

    /** Экран собеседника. */
    private val remoteSurface = WebRtcVideoSurface(egl, mirror = false)

    /** Экран своей камеры (фронтальная — зеркалом). */
    private val localSurface = WebRtcVideoSurface(egl, mirror = true, overlay = true)

    /** Камера. */
    private val camera = CameraXFrameSource(context)

    /** Фабрика libwebrtc (по первому peer connection). */
    private var factory: PeerConnectionFactory? = null

    /** Звуковой модуль libwebrtc (микрофон и воспроизведение звонка). */
    private var audioModule: JavaAudioDeviceModule? = null

    /** Текущее соединение WebRTC; `null` — ещё не создано. */
    private var link: WebRtcPeerLink? = null

    /** Кадры камеры идут в peer connection. */
    @Volatile
    private var toWebRtc = false

    /** Кадр собеседника уже был после очистки экрана. */
    @Volatile
    private var remoteSeen = false

    /** Закрыто. */
    private var closed = false

    /** Приёмник кадров собеседника: рисует и отмечает первый кадр. */
    private val remoteSink = VideoSink { frame ->
        remoteSurface.onFrame(frame)
        if (!remoteSeen) {
            remoteSeen = true
            main.post { onRemoteFrame?.invoke() }
        }
    }

    /** Экран собеседника. */
    override val remote: CallVideoSurface = remoteSurface

    /** Экран своей камеры. */
    override val local: CallVideoSurface = localSurface

    /** Первый кадр собеседника показан. */
    override var onRemoteFrame: (() -> Unit)? = null

    /** Разрешение камеры выдано. */
    override fun cameraAllowed(): Boolean =
        context.checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

    /** Включает камеру. */
    override suspend fun startCamera(front: Boolean): Boolean {
        if (!WebRtcRuntime.ensure(context)) return false
        localSurface.mirror = front
        return camera.start(front) { frame -> fanOut(frame) }
    }

    /** Выключает камеру. */
    override fun stopCamera() {
        camera.stop()
    }

    /** Идут ли кадры камеры в peer connection. */
    override fun routeLocal(sending: Boolean) {
        toWebRtc = sending
    }

    /** Новый peer connection. */
    override suspend fun openPeer(ice: VideoIceConfig, listener: VideoPeerListener): VideoPeerLink? {
        if (closed || !WebRtcRuntime.ensure(context)) return null
        // Звук звонка: микрофон и динамик ведёт libwebrtc, эхо- и шумоподавление — аппаратные, где есть (ADR-015).
        val adm = audioModule ?: JavaAudioDeviceModule.builder(context.applicationContext)
            .setUseHardwareAcousticEchoCanceler(true)
            .setUseHardwareNoiseSuppressor(true)
            .createAudioDeviceModule()
            .also { audioModule = it }
        // Фабрика: аппаратное кодирование и декодирование, где есть.
        val made = factory ?: PeerConnectionFactory.builder()
            .setAudioDeviceModule(adm)
            .setVideoEncoderFactory(DefaultVideoEncoderFactory(egl.eglBaseContext, true, true))
            .setVideoDecoderFactory(DefaultVideoDecoderFactory(egl.eglBaseContext))
            .createPeerConnectionFactory()
            .also { factory = it }
        return WebRtcPeerLink.open(made, ice, isCaller, listener, remoteSink)?.also {
            link?.close()
            link = it
        }
    }

    /** Очищает экран собеседника. */
    override fun clearRemote() {
        remoteSeen = false
    }

    /** Закрывает камеру, peer connection и OpenGL. */
    override fun close() {
        if (closed) return
        closed = true
        camera.release()
        link?.close()
        link = null
        factory?.dispose()
        factory = null
        audioModule?.release()
        audioModule = null
        // Экраны могут ещё рисовать: контекст OpenGL освобождается чуть позже.
        main.postDelayed({ egl.release() }, EGL_RELEASE_DELAY_MILLIS)
        AppLog.note("видео: железо закрыто")
    }

    /** Кадр камеры: превью всегда, в peer connection — если сессия включила отправку. */
    private fun fanOut(frame: VideoFrame) {
        localSurface.onFrame(frame)
        if (toWebRtc) link?.push(frame)
    }

    /** Числа. */
    private companion object {
        /** Через сколько освободить OpenGL после закрытия. */
        const val EGL_RELEASE_DELAY_MILLIS = 1_000L
    }
}
