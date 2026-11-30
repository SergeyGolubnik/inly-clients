/*
 * PhoneCameraSource.kt
 * Inly Android · Services · Камера
 *
 * Что делает: снимает кадр задней камерой телефона через CameraX (ImageCapture без превью) и отдаёт уменьшенный
 * JPEG; каждый снимок открывает камеру на свой короткий жизненный цикл.
 * Зачем: «Посмотреть» — главный инструмент ассистента; снимок не пишется на диск и живёт только в разговоре.
 * Без разрешения камеры снимок сразу отказывает, системный запрос показывает экран (.tech/conventions.md §2).
 * Связи: создаёт ServicesGraph; реализует CameraFrameSource; цикл — CaptureLifecycle; JPEG — JpegDownscaler.
 * Аналог на iOS — PhoneCameraSource.swift.
 */

package chat.inly.messenger.services.camera

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.util.Size
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.lifecycle.awaitInstance
import chat.inly.messenger.core.logging.AppLog
import chat.inly.messenger.core.util.DispatcherProvider
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

/**
 * Задняя камера телефона.
 *
 * @property context контекст приложения.
 * @property dispatchers диспетчеры: CameraX управляется с главного потока, JPEG сжимается в фоне.
 */
internal class PhoneCameraSource(
    private val context: Context,
    private val dispatchers: DispatcherProvider,
) : CameraFrameSource {
    /** Снимок с камеры телефона. */
    override val source: CameraSourceKind = CameraSourceKind.PHONE

    /** Снимает кадр: разрешение → камера → кадр за срок → уменьшенный JPEG. */
    override suspend fun capture(policy: ImagePolicy): CameraCapture {
        if (!permissionGranted()) return CameraCapture.Failed(CameraError.PERMISSION_DENIED)
        // Кадр или причина отказа; `null` — срок вышел.
        val frame = withTimeoutOrNull(CAPTURE_TIMEOUT_MILLIS) { withContext(dispatchers.main) { takeFrame(policy) } }
            ?: return CameraCapture.Failed(CameraError.TIMEOUT)
        return when (frame) {
            is Frame.Image -> withContext(dispatchers.default) { encode(frame.proxy, policy) }
            is Frame.Refused -> CameraCapture.Failed(frame.error)
        }
    }

    /** Открывает камеру на свой цикл, снимает кадр и закрывает камеру. Только главный поток. */
    private suspend fun takeFrame(policy: ImagePolicy): Frame {
        // Поставщик камер процесса.
        val provider = ProcessCameraProvider.awaitInstance(context)
        if (!provider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA)) return Frame.Refused(CameraError.UNAVAILABLE)
        // Снимок без превью, с наименьшей задержкой и размером рядом с нужным.
        val capture = ImageCapture.Builder()
            .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
            .setResolutionSelector(resolutionFor(policy))
            .build()
        // Цикл этого снимка.
        val lifecycle = CaptureLifecycle()
        return try {
            lifecycle.open()
            provider.bindToLifecycle(lifecycle, CameraSelector.DEFAULT_BACK_CAMERA, capture)
            awaitFrame(capture)
        } catch (failure: IllegalArgumentException) {
            AppLog.note("камера не открылась (${failure.javaClass.simpleName})")
            Frame.Refused(CameraError.UNAVAILABLE)
        } catch (failure: IllegalStateException) {
            AppLog.note("камера не открылась (${failure.javaClass.simpleName})")
            Frame.Refused(CameraError.UNAVAILABLE)
        } finally {
            provider.unbind(capture)
            lifecycle.close()
        }
    }

    /** Ждёт кадр от [capture]; ошибка CameraX — отказ снимка. */
    private suspend fun awaitFrame(capture: ImageCapture): Frame = suspendCancellableCoroutine { continuation ->
        capture.takePicture(
            context.mainExecutor,
            object : ImageCapture.OnImageCapturedCallback() {
                /** Кадр получен: он закрывается после сжатия, а при отмене ожидания — сразу. */
                override fun onCaptureSuccess(image: ImageProxy) {
                    continuation.resume(Frame.Image(image)) { _, _, _ -> image.close() }
                }

                /** CameraX не отдал кадр. */
                override fun onError(exception: ImageCaptureException) {
                    AppLog.note("снимок не получен: ошибка CameraX ${exception.imageCaptureError}")
                    continuation.resume(Frame.Refused(CameraError.CAPTURE_FAILED))
                }
            },
        )
    }

    /** Сжимает кадр [proxy] по правилам [policy] и закрывает его. */
    private fun encode(proxy: ImageProxy, policy: ImagePolicy): CameraCapture = proxy.use { image ->
        // Кадр картинкой; поворот — из сведений камеры.
        val bitmap = image.toBitmap()
        // JPEG по правилам разговора.
        val jpeg = JpegDownscaler.encode(bitmap, image.imageInfo.rotationDegrees, policy)
        bitmap.recycle()
        CameraCapture.Photo(jpeg)
    }

    /** Разрешение камеры выдано. */
    private fun permissionGranted(): Boolean =
        context.checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

    /** Размер кадра рядом с нужным: камера не снимает 12 Мп ради снимка в 768 px. */
    private fun resolutionFor(policy: ImagePolicy): ResolutionSelector = ResolutionSelector.Builder()
        .setResolutionStrategy(
            ResolutionStrategy(
                Size(
                    policy.maxDimension * CAPTURE_OVERSAMPLE,
                    policy.maxDimension * CAPTURE_OVERSAMPLE * ASPECT_HEIGHT / ASPECT_WIDTH,
                ),
                ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER,
            ),
        )
        .build()

    /** Кадр камеры или отказ. */
    private sealed interface Frame {
        /**
         * Кадр получен.
         *
         * @property proxy кадр CameraX; закрыть после сжатия.
         */
        class Image(val proxy: ImageProxy) : Frame

        /**
         * Кадра нет.
         *
         * @property error причина.
         */
        class Refused(val error: CameraError) : Frame
    }

    /** Сроки и размеры снимка. */
    private companion object {
        /** Срок снимка вместе с открытием камеры, мс. */
        const val CAPTURE_TIMEOUT_MILLIS = 10_000L

        /** Во сколько раз кадр камеры больше снимка: запас на поворот и резкость после уменьшения. */
        const val CAPTURE_OVERSAMPLE = 2

        /** Высота кадра 4:3 в долях ширины: числитель. */
        const val ASPECT_HEIGHT = 3

        /** Высота кадра 4:3 в долях ширины: знаменатель. */
        const val ASPECT_WIDTH = 4
    }
}
