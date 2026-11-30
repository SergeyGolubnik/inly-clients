package chat.inly.messenger.services.desktop

import chat.inly.messenger.services.communication.AvatarGeometry
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import javax.imageio.ImageIO
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Фото профиля десктопа: квадрат 512, JPEG не больше лимита; не картинка — null. */
class ImageIoAvatarEncoderTest {
    @Test fun squareJpegWithinLimit() {
        val png = ByteArrayOutputStream().also { ImageIO.write(BufferedImage(1200, 700, BufferedImage.TYPE_INT_RGB), "png", it) }.toByteArray()
        val jpeg = ImageIoAvatarEncoder().encode(png)!!
        val image = ImageIO.read(ByteArrayInputStream(jpeg))
        assertEquals(AvatarGeometry.SIDE, image.width)
        assertEquals(AvatarGeometry.SIDE, image.height)
        assertTrue(jpeg.size <= AvatarGeometry.MAX_BYTES)
    }

    @Test fun notAnImage() = assertNull(ImageIoAvatarEncoder().encode(byteArrayOf(1, 2, 3)))
}
