/*
 * StickerMaker.kt
 * Inly Desktop · Экран чата
 *
 * Что делает: стикер из картинки на компьютере (C-0126, ADR-115): середина фото в скруглённом квадрате с белой кромкой,
 *   картинка с прозрачностью — целиком; WebP 512 px.
 * Зачем: на телефоне кадр двигают пальцами (StickerCrop), на десктопе хватает середины.
 * Связи: StickerPicker (вкладка «Мои»), StickerStore.addOwn; вид — как StickerRender на Android.
 */

package chat.inly.desktop.ui

import chat.inly.messenger.core.logging.AppLog
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import org.jetbrains.skia.Paint
import org.jetbrains.skia.RRect
import org.jetbrains.skia.Rect
import org.jetbrains.skia.SamplingMode
import org.jetbrains.skia.Surface
import java.io.File
import kotlin.math.max
import kotlin.math.min

/** Сборка стикера. */
internal object StickerMaker {
    /** Сторона картинки, кромка и радиус углов — как в StickerCrop на телефоне. */
    private const val SIDE = 512f
    private const val EDGE = SIDE * 0.028f
    private const val CORNER = SIDE * 0.2f
    private const val QUALITY = 90

    /** Фото крупнее не читаем: стикеру столько не нужно. */
    private const val MAX_BYTES = 40L * 1024 * 1024

    /** Эмодзи на выбор — те же, что на телефоне. */
    val EMOJI: List<String> = listOf(
        "😀", "😂", "😍", "😎", "🥰", "😘", "🤗", "🤔", "😴", "😢", "😡", "😱",
        "👍", "👋", "🙏", "💪", "❤️", "🔥", "🎉", "🌹", "🐱", "🐶", "☕", "🏠",
    )

    /** WebP стикера из файла [file]; не картинка — `null`. */
    fun webp(file: File): ByteArray? = runCatching {
        require(file.length() in 1..MAX_BYTES)
        val photo = Image.makeFromEncoded(file.readBytes())
        val whole = photo.imageInfo.colorAlphaType != ColorAlphaType.OPAQUE
        val scale = SIDE / if (whole) max(photo.width, photo.height) else min(photo.width, photo.height)
        val width = photo.width * scale
        val height = photo.height * scale
        val target = Rect.makeXYWH((SIDE - width) / 2, (SIDE - height) / 2, width, height)
        val surface = Surface.makeRasterN32Premul(SIDE.toInt(), SIDE.toInt())
        val canvas = surface.canvas
        val paint = Paint().apply { color = 0xFFFFFFFF.toInt() }
        if (!whole) {
            canvas.drawRRect(RRect.makeXYWH(0f, 0f, SIDE, SIDE, CORNER), paint)
            canvas.clipRRect(RRect.makeXYWH(EDGE, EDGE, SIDE - 2 * EDGE, SIDE - 2 * EDGE, CORNER - EDGE), true)
        }
        canvas.drawImageRect(photo, Rect.makeWH(photo.width.toFloat(), photo.height.toFloat()), target, SamplingMode.MITCHELL, paint, true)
        surface.makeImageSnapshot().encodeToData(EncodedImageFormat.WEBP, QUALITY)?.bytes
    }.onFailure { AppLog.note("свой стикер: картинка не разобрана (${it.javaClass.simpleName})") }.getOrNull()
}
