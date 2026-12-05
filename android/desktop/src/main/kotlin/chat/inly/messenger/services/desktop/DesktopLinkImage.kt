/*
 * DesktopLinkImage.kt
 * Inly Desktop · Services · Превью ссылок
 *
 * Что делает: уменьшает картинку превью ссылки до 600 px по большей стороне и сжимает в JPEG не больше 150 КБ (ImageIO).
 * Зачем: на Android это делает AndroidAttachmentPreparer.linkImage (Bitmap), десктопу нужен свой путь (C-0053, ADR-073).
 * Связи: зовёт FileAttachmentPreparer.linkImage; пределы — PhotoGeometry.
 */

package chat.inly.messenger.services.desktop

import chat.inly.messenger.services.messages.PhotoGeometry
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import javax.imageio.IIOImage
import javax.imageio.ImageIO
import javax.imageio.ImageWriteParam

/** Сжатие картинки превью. */
internal object DesktopLinkImage {
    /**
     * JPEG и размеры кадра.
     *
     * @property bytes байты JPEG.
     * @property width ширина, px.
     * @property height высота, px.
     */
    class Jpeg(val bytes: ByteArray, val width: Int, val height: Int)

    /** Картинка [image] → JPEG в пределах; не читается или не укладывается — `null`. */
    fun shrink(image: ByteArray): Jpeg? {
        val source = ImageIO.read(ByteArrayInputStream(image)) ?: return null
        val (width, height) = PhotoGeometry.fit(source.width, source.height, PhotoGeometry.LINK_SIDE)
        val scaled = BufferedImage(width, height, BufferedImage.TYPE_INT_RGB)
        val graphics = scaled.createGraphics()
        graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR)
        graphics.color = java.awt.Color.WHITE // прозрачный PNG — на белом
        graphics.fillRect(0, 0, width, height)
        graphics.drawImage(source, 0, 0, width, height, null)
        graphics.dispose()
        val bytes = PhotoGeometry.LINK_QUALITIES.asSequence().map { jpeg(scaled, it) }
            .firstOrNull { it.size <= PhotoGeometry.LINK_MAX_BYTES } ?: return null
        return Jpeg(bytes, width, height)
    }

    private fun jpeg(image: BufferedImage, quality: Int): ByteArray {
        val writer = ImageIO.getImageWritersByFormatName("jpeg").next()
        val out = ByteArrayOutputStream()
        ImageIO.createImageOutputStream(out).use { stream ->
            writer.output = stream
            val params = writer.defaultWriteParam.apply {
                compressionMode = ImageWriteParam.MODE_EXPLICIT
                compressionQuality = quality / 100f
            }
            writer.write(null, IIOImage(image, null, null), params)
            writer.dispose()
        }
        return out.toByteArray()
    }
}
