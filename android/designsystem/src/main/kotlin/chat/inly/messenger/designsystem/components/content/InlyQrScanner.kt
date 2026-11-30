/*
 * InlyQrScanner.kt
 * Inly Android · Кит «Sova» · Компоненты · Содержимое
 *
 * Что делает: окно камеры, которое ищет в кадре QR-код: CameraX (превью + анализ кадров), чтение — QrFrameDecoder
 * (ZXing); найденный текст отдаёт в [onCode] на главном потоке, не чаще раза в секунду на один и тот же код.
 * Зачем: «Сканировать» в «Добавить контакт» (iOS `QRScannerPreview`). Работает без Google Play services; разрешение на
 * камеру запрашивает экран до показа этого окна.
 * Связи: используют экран приглашения; CameraX — camera-lifecycle и camera-view; чтение — qr/QrFrameDecoder.
 */

package chat.inly.messenger.designsystem.components.content

import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import chat.inly.messenger.core.logging.AppLog
import chat.inly.messenger.designsystem.preview.InlyPreviewSurface
import chat.inly.messenger.designsystem.preview.InlyPreviews
import chat.inly.messenger.designsystem.qr.QrFrameDecoder
import chat.inly.messenger.designsystem.theme.InlyTheme
import chat.inly.messenger.designsystem.tokens.InlyRadius
import chat.inly.messenger.designsystem.tokens.InlySize
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * Окно сканера QR. [onCode] получает текст найденного кода; [enabled] = `false` останавливает камеру (идёт погашение
 * кода или экран закрывается). Разрешение на камеру уже выдано.
 */
@Composable
public fun InlyQrScanner(onCode: (String) -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    // Палитра темы: подложка видна, пока камера не открылась.
    val colors = InlyTheme.colors
    val frameModifier = modifier
        .fillMaxWidth()
        .height(InlySize.qrScanner)
        .clip(InlyRadius.cardShape)
        .background(colors.surfaceCard)
    if (LocalInspectionMode.current) {
        // В превью камеры нет: пустая подложка нужного размера.
        Box(modifier = frameModifier)
        return
    }
    // Контекст, жизненный цикл экрана и последний обработчик кода.
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val currentOnCode by rememberUpdatedState(onCode)
    // Окно превью камеры живёт, пока в композиции этот элемент.
    val previewView = remember {
        PreviewView(context).apply { scaleType = PreviewView.ScaleType.FILL_CENTER }
    }
    DisposableEffect(enabled, lifecycleOwner) {
        // Поток анализа кадров и поставщик камеры; без enabled камера не открывается.
        val analysisExecutor: ExecutorService = Executors.newSingleThreadExecutor()
        val providerFuture = ProcessCameraProvider.getInstance(context)
        val decoder = QrFrameDecoder()
        var lastText: String? = null
        var lastAt = 0L
        if (enabled) {
            providerFuture.addListener(
                {
                    // Камера и её сценарии: превью + анализ; ошибка привязки пишется в журнал.
                    val provider = providerFuture.get()
                    val preview = Preview.Builder().build().also { it.surfaceProvider = previewView.surfaceProvider }
                    val analysis = ImageAnalysis.Builder()
                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                        .build()
                    analysis.setAnalyzer(analysisExecutor) { image ->
                        // Текст кода в кадре; один и тот же код чаще раза в секунду не повторяется.
                        val text = image.use { decode(decoder, it) }
                        val now = System.currentTimeMillis()
                        if (text != null && (text != lastText || now - lastAt > REPEAT_MILLIS)) {
                            lastText = text
                            lastAt = now
                            previewView.post { currentOnCode(text) }
                        }
                    }
                    try {
                        provider.unbindAll()
                        provider.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis)
                    } catch (error: IllegalStateException) {
                        AppLog.note("сканер QR: камера не открылась (${error.javaClass.simpleName})")
                    }
                },
                ContextCompat.getMainExecutor(context),
            )
        }
        onDispose {
            analysisExecutor.shutdown()
            if (providerFuture.isDone) providerFuture.get().unbindAll()
        }
    }
    AndroidView(factory = { previewView }, modifier = frameModifier)
}

/** Читает код из плоскости яркости кадра [image]: строки копируются без выравнивающих байт `rowStride`. */
private fun decode(decoder: QrFrameDecoder, image: ImageProxy): String? {
    // Плоскость Y: яркость, по байту на пиксель, строка занимает rowStride байт.
    val plane = image.planes[0]
    val width = image.width
    val height = image.height
    val stride = plane.rowStride
    val buffer = plane.buffer
    val luminance = ByteArray(width * height)
    for (row in 0 until height) {
        buffer.position(row * stride)
        buffer.get(luminance, row * width, width)
    }
    return decoder.decode(luminance, width, height)
}

/** Повтор того же кода не чаще чем раз в столько миллисекунд. */
private const val REPEAT_MILLIS = 1_000L

@InlyPreviews
@Composable
private fun InlyQrScannerPreview() {
    InlyPreviewSurface {
        InlyQrScanner(onCode = {})
    }
}
