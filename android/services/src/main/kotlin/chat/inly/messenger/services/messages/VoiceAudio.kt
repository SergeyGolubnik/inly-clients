/*
 * VoiceAudio.kt
 * Inly Android · Services · Сообщения
 *
 * Что делает: чистые операции над звуком голосовых сообщений: длительность PCM16, секунды к списанию (вверх до шага
 * 10 с), обрезка тишины по краям переведённой речи, WAV-контейнер для проигрывания.
 * Зачем: перевод идёт потоком PCM16 24 кГц, а проигрывается WAV-файлом рядом с оригиналом; тишина по краям модели
 * («хвост» после речи) не нужна слушателю (ADR-0044 iOS).
 * Связи: пользуются VoiceTranslationFlow и VoiceMessageTranslator; тест — VoiceAudioTest; аналог на iOS —
 * VoiceAudioFile.swift.
 */

package chat.inly.messenger.services.messages

import chat.inly.messenger.models.messages.MessagesTuning
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.ceil

/** Звук голосовых сообщений. */
internal object VoiceAudio {
    /** Частота дискретизации сессии перевода, Гц. */
    const val SAMPLE_RATE: Int = 24_000

    /** Байт на отсчёт PCM16. */
    private const val BYTES_PER_SAMPLE = 2

    /** Порог тишины: отсчёт тише этого значения (из 32768) не считается речью. */
    private const val SILENCE_LEVEL = 400

    /** Сколько звука оставить по краям после обрезки тишины, мс. */
    private const val EDGE_PADDING_MILLIS = 150

    /** Миллисекунд в секунде. */
    private const val MILLIS = 1_000

    /** Размер заголовка WAV, байт. */
    private const val WAV_HEADER = 44

    /** Длительность PCM16 [pcm16], секунды. */
    fun seconds(pcm16: ByteArray): Double = pcm16.size.toDouble() / (SAMPLE_RATE * BYTES_PER_SAMPLE)

    /** Секунды к списанию: длительность записи вверх до шага 10 с, не меньше одного шага (ADR-0044 iOS). */
    fun billedSeconds(seconds: Double): Int {
        // Шаг округления, секунды.
        val step = MessagesTuning.VOICE_BILLING_STEP_SECONDS
        return maxOf(step, ceil(seconds / step).toInt() * step)
    }

    /** Обрезает тишину по краям [pcm16], оставляя небольшой запас; полностью тихая запись возвращается как есть. */
    fun trimSilence(pcm16: ByteArray): ByteArray {
        // Отсчёты записи.
        val samples = ByteBuffer.wrap(pcm16).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
        val count = samples.remaining()
        val first = (0 until count).firstOrNull { abs(samples.get(it).toInt()) >= SILENCE_LEVEL }
        val last = (count - 1 downTo 0).firstOrNull { abs(samples.get(it).toInt()) >= SILENCE_LEVEL }
        if (first == null || last == null) return pcm16
        // Запас по краям в отсчётах.
        val padding = SAMPLE_RATE * EDGE_PADDING_MILLIS / MILLIS
        val from = (first - padding).coerceAtLeast(0)
        val to = (last + padding + 1).coerceAtMost(count)
        return pcm16.copyOfRange(from * BYTES_PER_SAMPLE, to * BYTES_PER_SAMPLE)
    }

    /** WAV-файл (PCM16 моно, [SAMPLE_RATE] Гц) из [pcm16]. */
    fun wav(pcm16: ByteArray): ByteArray {
        // Заголовок RIFF/WAVE с длинами данных.
        val header = ByteBuffer.allocate(WAV_HEADER).order(ByteOrder.LITTLE_ENDIAN)
        header.put("RIFF".toByteArray()).putInt(WAV_HEADER - RIFF_PREFIX + pcm16.size).put("WAVE".toByteArray())
        header.put("fmt ".toByteArray()).putInt(FMT_SIZE).putShort(PCM_FORMAT.toShort()).putShort(1)
        header.putInt(SAMPLE_RATE).putInt(SAMPLE_RATE * BYTES_PER_SAMPLE).putShort(BYTES_PER_SAMPLE.toShort())
        header.putShort(BITS_PER_SAMPLE.toShort())
        header.put("data".toByteArray()).putInt(pcm16.size)
        return header.array() + pcm16
    }

    /** Длина идентификатора и размера в начале RIFF: не входит в размер блока. */
    private const val RIFF_PREFIX = 8

    /** Размер блока формата PCM. */
    private const val FMT_SIZE = 16

    /** Код формата PCM. */
    private const val PCM_FORMAT = 1

    /** Бит на отсчёт. */
    private const val BITS_PER_SAMPLE = 16
}
