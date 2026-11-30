/*
 * VoiceAudioTest.kt
 * Inly Android · Services · Тесты · Сообщения
 *
 * Что делает: проверяет звук голосовых: длительность PCM16, секунды к списанию (вверх до шага 10 с, не меньше шага),
 * обрезку тишины по краям с запасом, заголовок и длины WAV.
 * Зачем: списание за перевод голосового считается по этим секундам (ADR-0044 iOS: тариф переводчика, шаг 10 с);
 * ошибка здесь — переплата или недоплата.
 * Связи: проверяет VoiceAudio.
 */

package chat.inly.messenger.services.messages

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Тесты звука голосовых сообщений. */
class VoiceAudioTest {
    /** Одна секунда PCM16 24 кГц — 48 000 байт. */
    @Test
    fun secondsFollowSampleRate() {
        assertEquals(1.0, VoiceAudio.seconds(ByteArray(VoiceAudio.SAMPLE_RATE * 2)), 0.0)
        assertEquals(0.0, VoiceAudio.seconds(ByteArray(0)), 0.0)
    }

    /** Секунды к списанию: вверх до 10, не меньше 10; кратное 10 не округляется ещё раз. */
    @Test
    fun billedSecondsRoundUpToStep() {
        assertEquals(10, VoiceAudio.billedSeconds(0.2))
        assertEquals(10, VoiceAudio.billedSeconds(10.0))
        assertEquals(20, VoiceAudio.billedSeconds(10.01))
        assertEquals(60, VoiceAudio.billedSeconds(59.0))
        assertEquals(60, VoiceAudio.billedSeconds(60.0))
        assertEquals(10, VoiceAudio.billedSeconds(0.0))
    }

    /** Тишина по краям обрезается с запасом 150 мс, середина с речью остаётся целиком. */
    @Test
    fun trimKeepsSpeechWithPadding() {
        // Дано: секунда тишины, 0,1 с «речи», секунда тишины.
        val silence = SAMPLE_RATE
        val speech = SAMPLE_RATE / TENTH
        val samples = ShortArray(silence + speech + silence)
        for (index in silence until silence + speech) samples[index] = LOUD
        // Звук в байтах.
        val pcm = toBytes(samples)

        // Когда: тишина обрезана.
        val trimmed = VoiceAudio.trimSilence(pcm)

        // Тогда: осталась речь и по 150 мс с каждого края.
        val padding = SAMPLE_RATE * PADDING_MILLIS / MILLIS
        assertEquals((speech + 2 * padding) * 2, trimmed.size)
    }

    /** Полностью тихая запись и пустая возвращаются как есть. */
    @Test
    fun silentAudioIsUntouched() {
        assertArrayEquals(ByteArray(SILENT), VoiceAudio.trimSilence(ByteArray(SILENT)))
        assertArrayEquals(ByteArray(0), VoiceAudio.trimSilence(ByteArray(0)))
    }

    /** WAV: заголовок RIFF/WAVE, формат PCM16 моно 24 кГц, длины данных совпадают с телом. */
    @Test
    fun wavHasCorrectHeader() {
        // Дано: десять отсчётов.
        val pcm = toBytes(ShortArray(TEN) { it.toShort() })

        // Когда: упаковано в WAV.
        val wav = VoiceAudio.wav(pcm)

        // Тогда: заголовок и данные.
        assertEquals("RIFF", String(wav.copyOfRange(0, 4)))
        assertEquals("WAVE", String(wav.copyOfRange(8, 12)))
        // Поля заголовка.
        val header = ByteBuffer.wrap(wav).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(pcm.size + WAV_HEADER - 8, header.getInt(4))
        assertEquals(1, header.getShort(20).toInt())
        assertEquals(1, header.getShort(22).toInt())
        assertEquals(VoiceAudio.SAMPLE_RATE, header.getInt(24))
        assertEquals(pcm.size, header.getInt(40))
        assertArrayEquals(pcm, wav.copyOfRange(WAV_HEADER, wav.size))
    }

    /** Отсчёты в байты PCM16 (little endian). */
    private fun toBytes(samples: ShortArray): ByteArray {
        // Буфер под отсчёты.
        val buffer = ByteBuffer.allocate(samples.size * 2).order(ByteOrder.LITTLE_ENDIAN)
        samples.forEach(buffer::putShort)
        return buffer.array()
    }

    /** Значения тестов. */
    private companion object {
        /** Отсчётов в секунде. */
        const val SAMPLE_RATE = 24_000

        /** Доля секунды речи: одна десятая. */
        const val TENTH = 10

        /** Громкий отсчёт. */
        const val LOUD: Short = 10_000

        /** Запас по краям, мс. */
        const val PADDING_MILLIS = 150

        /** Миллисекунд в секунде. */
        const val MILLIS = 1_000

        /** Размер тихой записи, байт. */
        const val SILENT = 1_000

        /** Десять отсчётов. */
        const val TEN = 10

        /** Размер заголовка WAV. */
        const val WAV_HEADER = 44
    }
}
