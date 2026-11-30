/*
 * PcmResamplerTest.kt
 * Inly Android · Services · Тесты · Сообщения
 *
 * Что делает: проверяет приведение звука к PCM16 моно 24 кГц: длину после смены частоты, смешивание каналов, значения
 * на константном сигнале, пустой и неверный вход.
 * Зачем: запись голосового бывает любой частоты и каналов; сессия перевода принимает только 24 кГц моно.
 * Связи: проверяет PcmResampler.
 */

package chat.inly.messenger.services.messages

import org.junit.Assert.assertEquals
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Тесты приведения звука. */
class PcmResamplerTest {
    /** 48 кГц → 24 кГц вдвое сокращает число отсчётов; 24 кГц остаётся как есть. */
    @Test
    fun sampleRateChangesLength() {
        assertEquals(SECOND * 2, PcmResampler.toMono24k(ShortArray(OUT_RATE * 2), 1, OUT_RATE * 2).size)
        assertEquals(OUT_RATE * 2, PcmResampler.toMono24k(ShortArray(OUT_RATE), 1, OUT_RATE).size)
        assertEquals(OUT_RATE * 2, PcmResampler.toMono24k(ShortArray(OUT_RATE * 2), 1, OUT_RATE * 2).size)
    }

    /** Стерео смешивается в среднее; константный сигнал остаётся константой. */
    @Test
    fun stereoIsAveraged() {
        // Дано: левый канал 1000, правый 3000.
        val stereo = ShortArray(OUT_RATE * 2) { if (it % 2 == 0) LEFT else RIGHT }

        // Когда: приведено к 24 кГц моно.
        val bytes = PcmResampler.toMono24k(stereo, 2, OUT_RATE)
        val out = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()

        // Тогда: среднее на всех отсчётах.
        assertEquals(OUT_RATE, out.remaining())
        assertEquals(((LEFT + RIGHT) / 2).toShort(), out.get(0))
        assertEquals(((LEFT + RIGHT) / 2).toShort(), out.get(out.remaining() - 1))
    }

    /** Пустой звук и неверные параметры дают пустой результат. */
    @Test
    fun invalidInputGivesEmpty() {
        assertEquals(0, PcmResampler.toMono24k(ShortArray(0), 1, OUT_RATE).size)
        assertEquals(0, PcmResampler.toMono24k(ShortArray(SECOND), 0, OUT_RATE).size)
        assertEquals(0, PcmResampler.toMono24k(ShortArray(SECOND), 1, 0).size)
    }

    /** Значения тестов. */
    private companion object {
        /** Частота выхода. */
        const val OUT_RATE = 24_000

        /** Секунда в байтах PCM16 24 кГц делённая на два: удобная длина. */
        const val SECOND = 24_000

        /** Левый канал. */
        const val LEFT: Short = 1_000

        /** Правый канал. */
        const val RIGHT: Short = 3_000
    }
}
