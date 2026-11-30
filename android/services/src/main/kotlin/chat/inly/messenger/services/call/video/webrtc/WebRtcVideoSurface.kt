/*
 * WebRtcVideoSurface.kt
 * Inly Android · Services · Видеозвонок · WebRTC
 *
 * Что делает: «экран» видео на `SurfaceViewRenderer` libwebrtc: принимает кадры (`VideoSink`) от peer connection,
 * камеры и декодера реле и рисует их в `View`, который отдаёт экрану звонка.
 * Зачем: экран звонка не видит типы libwebrtc; кадры, пришедшие до появления `View` (экран пересоздан), не копятся,
 * а теряются — следующий кадр придёт через 33–66 мс.
 * Связи: создаёт WebRtcVideoMedia; рисует InlyVideoSurface (:designsystem) через CallVideoSurface.
 */

package chat.inly.messenger.services.call.video.webrtc

import android.content.Context
import android.view.View
import chat.inly.messenger.services.call.video.CallVideoSurface
import org.webrtc.EglBase
import org.webrtc.RendererCommon
import org.webrtc.SurfaceViewRenderer
import org.webrtc.VideoFrame
import org.webrtc.VideoSink

/**
 * Экран видео на libwebrtc.
 *
 * @property egl общий контекст OpenGL (один на видеосессию).
 * @param mirror зеркалить картинку с самого начала (своя фронтальная камера).
 * @property onFirstFrame первый кадр нарисован.
 */
internal class WebRtcVideoSurface(
    private val egl: EglBase,
    mirror: Boolean,
    /**
     * Поверх другого видео (своя плитка над собеседником): без этого SurfaceView уходит
     * под полноэкранный (свой кадр пуст).
     */
    private val overlay: Boolean = false,
    private val onFirstFrame: () -> Unit = {},
) : CallVideoSurface, VideoSink {
    /** Зеркалить картинку: фронтальная камера на своём превью. */
    @Volatile
    var mirror: Boolean = mirror
        set(value) {
            field = value
            renderer?.setMirror(value)
        }

    /** Отрисовщик живого `View`; `null` — экрана нет. */
    @Volatile
    private var renderer: SurfaceViewRenderer? = null

    /** `View` для экрана звонка. */
    override fun createView(context: Context): View {
        // Отрисовщик: заполняет рамку, аппаратное масштабирование.
        val view = SurfaceViewRenderer(context)
        if (overlay) view.setZOrderMediaOverlay(true)
        view.init(
            egl.eglBaseContext,
            object : RendererCommon.RendererEvents {
                /** Первый кадр нарисован. */
                override fun onFirstFrameRendered() = onFirstFrame()

                /** Размер кадра изменился: рамка не пересчитывается, масштаб — заполнить. */
                override fun onFrameResolutionChanged(videoWidth: Int, videoHeight: Int, rotation: Int) = Unit
            },
        )
        view.setEnableHardwareScaler(true)
        view.setScalingType(RendererCommon.ScalingType.SCALE_ASPECT_FILL)
        view.setMirror(mirror)
        renderer = view
        return view
    }

    /** Освобождает [view]. */
    override fun releaseView(view: View) {
        if (renderer === view) renderer = null
        (view as? SurfaceViewRenderer)?.release()
    }

    /** Кадр: рисуется, если экран есть. */
    override fun onFrame(frame: VideoFrame) {
        renderer?.onFrame(frame)
    }
}
