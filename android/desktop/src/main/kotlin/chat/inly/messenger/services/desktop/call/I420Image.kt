// I420 → RGB (BT.601, полный диапазон как в libwebrtc для превью) с поворотом кадра (C-0027 Ф4).
package chat.inly.messenger.services.desktop.call

import dev.onvoid.webrtc.media.video.I420Buffer
import java.awt.image.BufferedImage

internal object I420Image {
    fun toImage(buffer: I420Buffer, rotation: Int): BufferedImage {
        val w = buffer.width
        val h = buffer.height
        val y = buffer.dataY
        val u = buffer.dataU
        val v = buffer.dataV
        val sy = buffer.strideY
        val su = buffer.strideU
        val sv = buffer.strideV
        val rgb = IntArray(w * h)
        for (row in 0 until h) {
            for (col in 0 until w) {
                val yy = (y.get(row * sy + col).toInt() and 0xFF) - 16
                val uu = (u.get((row / 2) * su + col / 2).toInt() and 0xFF) - 128
                val vv = (v.get((row / 2) * sv + col / 2).toInt() and 0xFF) - 128
                val c = 298 * yy
                val r = ((c + 409 * vv + 128) shr 8).coerceIn(0, 255)
                val g = ((c - 100 * uu - 208 * vv + 128) shr 8).coerceIn(0, 255)
                val b = ((c + 516 * uu + 128) shr 8).coerceIn(0, 255)
                rgb[row * w + col] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
            }
        }
        return rotate(rgb, w, h, rotation)
    }

    private fun rotate(rgb: IntArray, w: Int, h: Int, rotation: Int): BufferedImage {
        val turned = rotation == 90 || rotation == 270
        val out = BufferedImage(if (turned) h else w, if (turned) w else h, BufferedImage.TYPE_INT_ARGB)
        for (row in 0 until h) {
            for (col in 0 until w) {
                val (x, yy) = when (rotation) {
                    90 -> (h - 1 - row) to col
                    180 -> (w - 1 - col) to (h - 1 - row)
                    270 -> row to (w - 1 - col)
                    else -> col to row
                }
                out.setRGB(x, yy, rgb[row * w + col])
            }
        }
        return out
    }
}
