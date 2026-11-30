/*
 * QrFrameDecoder.kt
 * Inly Android · Кит «Sova» · QR
 *
 * Что делает: читает QR-код из кадра яркости (плоскость Y камеры): ZXing, только формат QR, режим TRY_HARDER.
 * Зачем: приглашение «Общения» читается камерой без Google Play services и ML Kit (STATE: штрихкод без Play
 * Services не читался); логика отделена от CameraX, поэтому проверяется юнит-тестом на сгенерированном коде.
 * Связи: пользуется InlyQrScanner; проверяет QrFrameDecoderTest; библиотека — com.google.zxing:core.
 */

package chat.inly.messenger.designsystem.qr

import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.ReaderException
import com.google.zxing.common.HybridBinarizer

/** Чтение QR из кадра яркости. */
public class QrFrameDecoder {
    /** Читатель ZXing: только QR, глубокий поиск. */
    private val reader = MultiFormatReader().apply {
        setHints(
            mapOf(
                DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE),
                DecodeHintType.TRY_HARDER to true,
            ),
        )
    }

    /**
     * Текст QR-кода в кадре [width] × [height] из яркостей [luminance] (по байту на пиксель, строка за строкой);
     * `null` — кода в кадре нет.
     */
    public fun decode(luminance: ByteArray, width: Int, height: Int): String? {
        // Источник и двоичная картинка для поиска кода.
        val source = PlanarYUVLuminanceSource(luminance, width, height, 0, 0, width, height, false)
        val bitmap = BinaryBitmap(HybridBinarizer(source))
        return try {
            reader.decodeWithState(bitmap).text
        } catch (_: ReaderException) {
            null
        } finally {
            reader.reset()
        }
    }
}
