/*
 * CameraXFrameSource.kt
 * Inly Android · Services · Видеозвонок · WebRTC
 *
 * Что делает: снимает видео камерой телефона через CameraX (ImageAnalysis, YUV_420_888, 640×480) и отдаёт кадры
 * `VideoFrame` libwebrtc вместе с поворотом; фронтальную и основную камеру переключает остановка и новый запуск.
 * Зачем: один захват питает превью, peer connection и кодер реле; камера открывается на свой жизненный цикл, не
 * зависящий от экрана (звонок идёт и с погасшим экраном, а камера в фоне выключается сессией).
 * Связи: создаёт WebRtcVideoMedia; цикл — CaptureLifecycle (пакет camera); кадры — I420Frames. Аналог на iOS —
 * VideoCameraFeed.swift.
 */

package chat.inly.messenger.services.call.video.webrtc

import android.content.Context
import android.util.Size
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.lifecycle.awaitInstance
import chat.inly.messenger.core.logging.AppLog
import chat.inly.messenger.services.call.video.VideoTuning
import chat.inly.messenger.services.camera.CaptureLifecycle
import org.webrtc.VideoFrame
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * Камера звонка.
 *
 * @property context контекст приложения.
 */
internal class CameraXFrameSource(private val context: Context) {
    /** Поток разбора кадров: не главный. */
    private val executor: ExecutorService = Executors.newSingleThreadExecutor { task ->
        Thread(task, "call-video-camera")
    }

    /** Камера открыта: цикл, поставщик и анализ. */
    private var session: Session? = null

    /**
     * Включает камеру ([front] — фронтальная); кадры идут в [onFrame] на потоке камеры (кадр отдаётся на время
     * вызова — удерживать его нужно через `retain`). `false` — камера не открылась. Только главный поток.
     */
    suspend fun start(front: Boolean, onFrame: (VideoFrame) -> Unit): Boolean {
        stop()
        return try {
            // Поставщик камер процесса и нужная камера.
            val provider = ProcessCameraProvider.awaitInstance(context)
            val selector = if (front) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
            if (!provider.hasCamera(selector)) return false
            // Анализ кадров: самый свежий, без очереди.
            val analysis = ImageAnalysis.Builder()
                .setResolutionSelector(
                    ResolutionSelector.Builder()
                        .setResolutionStrategy(
                            ResolutionStrategy(
                                Size(VideoTuning.CAMERA_WIDTH, VideoTuning.CAMERA_HEIGHT),
                                ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER,
                            ),
                        )
                        .build(),
                )
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_YUV_420_888)
                .build()
            analysis.setAnalyzer(executor) { image -> deliver(image, onFrame) }
            // Свой жизненный цикл камеры.
            val lifecycle = CaptureLifecycle()
            lifecycle.open()
            provider.bindToLifecycle(lifecycle, selector, analysis)
            session = Session(provider, lifecycle, analysis)
            true
        } catch (failure: IllegalArgumentException) {
            AppLog.note("видео: камера не открылась (${failure.javaClass.simpleName})")
            false
        } catch (failure: IllegalStateException) {
            AppLog.note("видео: камера не открылась (${failure.javaClass.simpleName})")
            false
        }
    }

    /** Выключает камеру. Только главный поток. */
    fun stop() {
        // Открытая камера.
        val open = session ?: return
        session = null
        open.analysis.clearAnalyzer()
        open.provider.unbind(open.analysis)
        open.lifecycle.close()
    }

    /** Закрывает поток разбора (конец звонка). */
    fun release() {
        stop()
        executor.shutdown()
    }

    /** Кадр CameraX → кадр libwebrtc → потребителям; образ закрывается всегда. */
    private fun deliver(image: ImageProxy, onFrame: (VideoFrame) -> Unit) {
        image.use { proxy ->
            // Плоскости образа.
            val planes = proxy.planes.map { YuvPlane(it.buffer, it.rowStride, it.pixelStride) }
            val buffer = I420Frames.fromPlanes(planes[0], planes[1], planes[2], proxy.width, proxy.height)
            // Кадр: поворот и время камеры.
            val frame = VideoFrame(buffer, proxy.imageInfo.rotationDegrees, proxy.imageInfo.timestamp)
            try {
                onFrame(frame)
            } finally {
                frame.release()
            }
        }
    }

    /**
     * Открытая камера.
     *
     * @property provider поставщик камер.
     * @property lifecycle цикл камеры.
     * @property analysis анализ кадров.
     */
    private class Session(
        val provider: ProcessCameraProvider,
        val lifecycle: CaptureLifecycle,
        val analysis: ImageAnalysis,
    )
}
