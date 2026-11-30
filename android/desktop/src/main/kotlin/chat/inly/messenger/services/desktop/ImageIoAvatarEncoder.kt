// Фото профиля на десктопе (C-0027 Ф3): то же, что AndroidAvatarEncoder, на javax.imageio — квадрат по центру,
// сторона AvatarGeometry.SIDE, JPEG с понижением качества до AvatarGeometry.MAX_BYTES.
package chat.inly.messenger.services.desktop

import chat.inly.messenger.services.communication.AvatarEncoder
import chat.inly.messenger.services.communication.AvatarGeometry
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import javax.imageio.IIOImage
import javax.imageio.ImageIO
import javax.imageio.ImageWriteParam

internal class ImageIoAvatarEncoder : AvatarEncoder {
    override fun encode(source: ByteArray): ByteArray? {
        val decoded = ImageIO.read(ByteArrayInputStream(source)) ?: return null
        val (x, y, edge) = AvatarGeometry.centerSquare(decoded.width, decoded.height)
        val side = AvatarGeometry.SIDE
        val scaled = BufferedImage(side, side, BufferedImage.TYPE_INT_RGB)
        scaled.createGraphics().apply {
            setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC)
            drawImage(decoded, 0, 0, side, side, x, y, x + edge, y + edge, null)
            dispose()
        }
        return compress(scaled)
    }

    private fun compress(image: BufferedImage): ByteArray? {
        val writer = ImageIO.getImageWritersByFormatName("jpeg").next()
        try {
            for (quality in AvatarGeometry.QUALITIES) {
                val out = ByteArrayOutputStream()
                ImageIO.createImageOutputStream(out).use { stream ->
                    writer.output = stream
                    val param = writer.defaultWriteParam.apply {
                        compressionMode = ImageWriteParam.MODE_EXPLICIT
                        compressionQuality = quality / 100f
                    }
                    writer.write(null, IIOImage(image, null, null), param)
                }
                if (out.size() <= AvatarGeometry.MAX_BYTES) return out.toByteArray()
            }
            return null
        } finally {
            writer.dispose()
        }
    }
}
