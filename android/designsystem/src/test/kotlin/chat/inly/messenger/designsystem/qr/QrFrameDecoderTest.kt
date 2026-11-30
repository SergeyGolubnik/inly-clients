/*
 * QrFrameDecoderTest.kt
 * Inly Android · Кит «Sova» · Тесты · QR
 *
 * Что делает: проверяет чтение QR из кадра яркости: код, нарисованный ZXing (ссылка приглашения), читается в исходный
 * текст — прямо, с серым фоном и повёрнутым на 90°; пустой кадр даёт `null`.
 * Зачем: сканирование приглашений идёт без Google Play services (STATE: штрихкод по снимку не читался); этот тест —
 * единственная проверка чтения без камеры.
 * Связи: проверяет QrFrameDecoder; кадр строится из матрицы ZXing (то же кодирование использует InlyQrCode).
 */

package chat.inly.messenger.designsystem.qr

import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.common.BitMatrix
import com.google.zxing.qrcode.QRCodeWriter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Тесты чтения QR из кадра. */
class QrFrameDecoderTest {
    /** Читатель под тестом. */
    private val decoder = QrFrameDecoder()

    /** Ссылка приглашения читается обратно в тот же текст. */
    @Test
    fun readsInviteLink() {
        // Дано: кадр с QR ссылки приглашения.
        val frame = frame("https://inly.chat/c/7K2M9QXA")

        // Когда/тогда: текст совпал.
        assertEquals("https://inly.chat/c/7K2M9QXA", decoder.decode(frame.pixels, frame.width, frame.height))
    }

    /** Код, повёрнутый на четверть оборота (телефон держат боком), читается так же. */
    @Test
    fun readsRotatedCode() {
        // Дано: тот же кадр, повёрнутый на 90°.
        val frame = frame("inly://c/7K2M9QXA").rotated()

        // Когда/тогда: текст совпал.
        assertEquals("inly://c/7K2M9QXA", decoder.decode(frame.pixels, frame.width, frame.height))
    }

    /** В кадре без кода — `null`, и читатель после этого читает следующий кадр. */
    @Test
    fun emptyFrameGivesNull() {
        // Дано: серый кадр без кода.
        val blank = ByteArray(BLANK_SIDE * BLANK_SIDE) { GRAY }

        // Когда/тогда: кода нет; следующий кадр с кодом читается.
        assertNull(decoder.decode(blank, BLANK_SIDE, BLANK_SIDE))
        // Кадр с кодом после пустого.
        val frame = frame("7K2M9QXA")
        assertEquals("7K2M9QXA", decoder.decode(frame.pixels, frame.width, frame.height))
    }

    /**
     * Кадр яркости.
     *
     * @property pixels яркости по байту на пиксель, строка за строкой.
     * @property width ширина кадра.
     * @property height высота кадра.
     */
    private class Frame(val pixels: ByteArray, val width: Int, val height: Int) {
        /** Тот же кадр, повёрнутый на 90° по часовой стрелке. */
        fun rotated(): Frame {
            // Пиксели повёрнутого кадра: строка нового кадра — столбец старого снизу вверх.
            val out = ByteArray(pixels.size)
            for (y in 0 until height) {
                for (x in 0 until width) {
                    out[x * height + (height - 1 - y)] = pixels[y * width + x]
                }
            }
            return Frame(out, height, width)
        }
    }

    /** Кадр с QR текста [text]: модуль 8 пикселей, светлая рамка и серый шум вокруг. */
    private fun frame(text: String): Frame {
        // Матрица кода без рамки и размер кадра с полем.
        val matrix: BitMatrix = QRCodeWriter().encode(
            text,
            BarcodeFormat.QR_CODE,
            0,
            0,
            mapOf(EncodeHintType.MARGIN to 0),
        )
        val side = (matrix.width + 2 * QUIET) * MODULE
        val pixels = ByteArray(side * side) { WHITE }
        for (y in 0 until side) {
            for (x in 0 until side) {
                // Модуль под пикселем; вне кода — светлое поле.
                val mx = x / MODULE - QUIET
                val my = y / MODULE - QUIET
                val inside = mx in 0 until matrix.width && my in 0 until matrix.height
                if (inside && matrix[mx, my]) pixels[y * side + x] = BLACK
            }
        }
        return Frame(pixels, side, side)
    }

    /** Значения кадров. */
    private companion object {
        /** Пикселей на модуль. */
        const val MODULE = 8

        /** Модулей тихой зоны. */
        const val QUIET = 4

        /** Светлый пиксель. */
        const val WHITE: Byte = -1

        /** Тёмный пиксель. */
        const val BLACK: Byte = 0

        /** Серый пиксель. */
        const val GRAY: Byte = 100

        /** Сторона пустого кадра. */
        const val BLANK_SIDE = 200
    }
}
