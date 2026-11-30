/*
 * PcmResampler.kt
 * Inly Android · Services · Сообщения
 *
 * Что делает: приводит звук записи к виду, который ждёт сессия перевода: смешивает каналы в один и переводит частоту
 * в 24 кГц линейной интерполяцией; результат — PCM16 little endian.
 * Зачем: запись голосового бывает 24, 44,1 и 48 кГц, моно и стерео (AAC); сессия перевода принимает только PCM16 моно
 * 24 кГц (ADR-0044 iOS).
 * Связи: пользуется AndroidVoiceDecoder; тест — PcmResamplerTest. Без Android API: проверяется юнит-тестом.
 */

package chat.inly.messenger.services.messages

import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Приведение звука к PCM16 моно 24 кГц. */
internal object PcmResampler {
    /**
     * Звук [samples] (отсчёты каналов по очереди) с [channels] каналами и частотой [sampleRate] Гц как PCM16 моно
     * [VoiceAudio.SAMPLE_RATE] Гц, little endian.
     */
    fun toMono24k(samples: ShortArray, channels: Int, sampleRate: Int): ByteArray {
        if (channels <= 0 || sampleRate <= 0 || samples.isEmpty()) return ByteArray(0)
        // Моно: среднее по каналам каждого отсчёта.
        val frames = samples.size / channels
        val mono = FloatArray(frames) { frame ->
            // Сумма отсчётов всех каналов одного кадра.
            var sum = 0f
            for (channel in 0 until channels) sum += samples[frame * channels + channel]
            sum / channels
        }
        // Выходная длина и линейная интерполяция.
        val outLength = (frames.toLong() * VoiceAudio.SAMPLE_RATE / sampleRate).toInt()
        val out = ByteBuffer.allocate(outLength * 2).order(ByteOrder.LITTLE_ENDIAN)
        val step = sampleRate.toDouble() / VoiceAudio.SAMPLE_RATE
        for (index in 0 until outLength) {
            // Положение выходного отсчёта во входном звуке и соседние входные отсчёты.
            val position = index * step
            val left = position.toInt().coerceAtMost(frames - 1)
            val right = (left + 1).coerceAtMost(frames - 1)
            val fraction = (position - left).toFloat()
            val value = mono[left] * (1 - fraction) + mono[right] * fraction
            out.putShort(value.toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort())
        }
        return out.array()
    }
}
