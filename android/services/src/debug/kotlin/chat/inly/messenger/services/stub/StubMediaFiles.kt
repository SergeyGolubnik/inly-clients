/*
 * StubMediaFiles.kt
 * Inly Android · Services · Отладка · Сервер-заглушка
 *
 * Что делает: делает файлы для вложений собеседника заглушки: картинку-градиент JPEG, звук-тон WAV и текстовый
 * документ.
 * Зачем: фото, голосовое и документ от «собеседника» на эмуляторе без камеры и микрофона (блок H паритета).
 * Связи: пользуется StubPeerReplies.
 */

package chat.inly.messenger.services.stub

import android.graphics.Bitmap
import android.graphics.Color
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.sin

/** Файлы-образцы. */
internal object StubMediaFiles {
    /** Картинка [width] × [height]: плавный градиент, JPEG. */
    fun photo(width: Int = PHOTO_WIDTH, height: Int = PHOTO_HEIGHT): ByteArray {
        // Холст с градиентом.
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        for (x in 0 until width) {
            for (y in 0 until height) {
                bitmap.setPixel(x, y, Color.rgb(x * COLOR_MAX / width, y * COLOR_MAX / height, COLOR_MIDDLE))
            }
        }
        // Сжатый JPEG.
        val out = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)
        return out.toByteArray()
    }

    /** Звук-тон [seconds] секунд: моно 16 бит, 16 кГц, WAV; плеер и разборщик голоса читают его как запись. */
    fun voice(seconds: Int = VOICE_SECONDS): ByteArray {
        // Сколько отсчётов в звуке.
        val samples = seconds * SAMPLE_RATE
        // Отсчёты тона.
        val data = ByteBuffer.allocate(samples * BYTES_PER_SAMPLE).order(ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until samples) {
            // Значение отсчёта.
            val tone = sin(2.0 * PI * TONE_HZ * i / SAMPLE_RATE) * AMPLITUDE
            data.putShort(tone.toInt().toShort())
        }
        // Заголовок WAV.
        val header = ByteBuffer.allocate(WAV_HEADER).order(ByteOrder.LITTLE_ENDIAN)
        header.put("RIFF".toByteArray()).putInt(WAV_HEADER - RIFF_PREFIX + data.capacity())
        header.put("WAVEfmt ".toByteArray()).putInt(FMT_SIZE).putShort(PCM.toShort()).putShort(1)
        header.putInt(SAMPLE_RATE).putInt(SAMPLE_RATE * BYTES_PER_SAMPLE).putShort(BYTES_PER_SAMPLE.toShort())
        header.putShort(BITS.toShort()).put("data".toByteArray()).putInt(data.capacity())
        return header.array() + data.array()
    }

    /** Текстовый документ. */
    fun document(): ByteArray = "Sova stub document\n".repeat(DOCUMENT_LINES).toByteArray()

    /** Размеры и параметры образцов. */

    /** Ширина фото образца, пикселей. */
    private const val PHOTO_WIDTH = 320

    /** Высота фото образца, пикселей. */
    private const val PHOTO_HEIGHT = 240

    /** Наибольшее значение цвета. */
    private const val COLOR_MAX = 255

    /** Середина цвета для синего канала. */
    private const val COLOR_MIDDLE = 128

    /** Качество JPEG образца. */
    private const val JPEG_QUALITY = 80

    /** Секунд в звуке образца. */
    private const val VOICE_SECONDS = 3

    /** Частота дискретизации, Гц. */
    private const val SAMPLE_RATE = 16_000

    /** Байт на отсчёт. */
    private const val BYTES_PER_SAMPLE = 2

    /** Бит на отсчёт. */
    private const val BITS = 16

    /** Частота тона, Гц. */
    private const val TONE_HZ = 440.0

    /** Громкость тона. */
    private const val AMPLITUDE = 8_000.0

    /** Размер заголовка WAV, байт. */
    private const val WAV_HEADER = 44

    /** Байт заголовка, не входящих в размер RIFF. */
    private const val RIFF_PREFIX = 8

    /** Размер блока формата. */
    private const val FMT_SIZE = 16

    /** Код формата PCM. */
    private const val PCM = 1

    /** Строк в документе образца. */
    private const val DOCUMENT_LINES = 20
}
