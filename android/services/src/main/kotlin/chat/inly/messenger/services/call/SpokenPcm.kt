/*
 * SpokenPcm.kt
 * Inly Android · Services · Звонки
 *
 * Что делает: превращает WAV системного синтезатора речи (PCM16, любая частота, моно или стерео) в моно PCM16 24 кГц —
 * звук, который играет плеер звонка.
 * Зачем: `TextToSpeech.synthesizeToFile` пишет WAV на частоте голоса (обычно 22,05 кГц); плеер звонка принимает только
 * 24 кГц моно (как реле).
 * Связи: пользуется AndroidCallSpokenHint; проверяется SpokenPcmTest.
 */

package chat.inly.messenger.services.call

import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Разбор и пересчёт WAV синтезатора. */
internal object SpokenPcm {
    /** Частота звука звонка, Гц. */
    const val TARGET_RATE = 24_000

    /** Размер заголовка RIFF: «RIFF», размер, «WAVE». */
    private const val RIFF_HEADER = 12

    /** Размер заголовка блока: имя и длина. */
    private const val CHUNK_HEADER = 8

    /** Байт в 16-битном отсчёте. */
    private const val SAMPLE_BYTES = 2

    /** Формат PCM в блоке `fmt `. */
    private const val FORMAT_PCM = 1

    /** Разрядность отсчёта, которую умеет разбор. */
    private const val BITS_16 = 16

    /** Длина имени блока и сигнатур, байт. */
    private const val TAG = 4

    /** Наименьшая длина блока fmt: формат, каналы, частота, скорость, выравнивание, разрядность. */
    private const val FMT_MIN = 16

    /** Смещение числа каналов в блоке fmt. */
    private const val FMT_CHANNELS = 2

    /** Смещение частоты в блоке fmt. */
    private const val FMT_RATE = 4

    /** Смещение разрядности в блоке fmt. */
    private const val FMT_BITS = 14

    /**
     * Звук WAV: каналы, частота и где лежат данные.
     *
     * @property channels число каналов.
     * @property rate частота, Гц.
     * @property start смещение данных в файле.
     * @property length длина данных, байт.
     */
    private class Wav(val channels: Int, val rate: Int, val start: Int, val length: Int)

    /** WAV [wav] как моно PCM16 24 кГц; `null` — не PCM16 или файл повреждён. */
    fun toCallPcm(wav: ByteArray): ByteArray? {
        // Параметры звука; повреждённый файл не разбирается.
        val info = parse(wav) ?: return null
        val buffer = ByteBuffer.wrap(wav).order(ByteOrder.LITTLE_ENDIAN)
        return resample(mono(buffer, info), info.rate)
    }

    /** Разбор блоков RIFF до блока данных; `null` — не PCM16, нет `fmt ` или данных. */
    private fun parse(wav: ByteArray): Wav? {
        if (wav.size < RIFF_HEADER || String(wav, 0, TAG, Charsets.US_ASCII) != "RIFF") return null
        // Файл как буфер.
        val buffer = ByteBuffer.wrap(wav).order(ByteOrder.LITTLE_ENDIAN)
        // Формат из блока fmt: каналы и частота; ноль — блока ещё не было.
        var channels = 0
        var rate = 0
        var offset = RIFF_HEADER
        while (offset + CHUNK_HEADER <= wav.size) {
            // Имя блока, начало и длина его тела.
            val name = String(wav, offset, TAG, Charsets.US_ASCII)
            val body = offset + CHUNK_HEADER
            val length = chunkLength(buffer.getInt(offset + TAG), body, wav.size)
            when {
                name == "fmt " && length >= FMT_MIN -> {
                    if (!isPcm16(buffer, body)) return null
                    channels = buffer.getShort(body + FMT_CHANNELS).toInt()
                    rate = buffer.getInt(body + FMT_RATE)
                }
                name == "data" -> return if (channels > 0 && rate > 0) Wav(channels, rate, body, length) else null
            }
            offset = body + length + (length and 1)
        }
        return null
    }

    /** Длина блока: объявленная, а у потока (ноль или за границей файла) — до конца файла. */
    private fun chunkLength(declared: Int, body: Int, size: Int): Int =
        if (declared <= 0 || body + declared > size) size - body else declared

    /** Блок fmt в [buffer] со смещением [body] описывает несжатый PCM, 16 бит. */
    private fun isPcm16(buffer: ByteBuffer, body: Int): Boolean =
        buffer.getShort(body).toInt() == FORMAT_PCM && buffer.getShort(body + FMT_BITS).toInt() == BITS_16

    /** Отсчёты блока данных, усреднённые по каналам. */
    private fun mono(buffer: ByteBuffer, wav: Wav): ShortArray {
        // Кадров целиком: по одному отсчёту на канал.
        val frames = wav.length / (SAMPLE_BYTES * wav.channels)
        return ShortArray(frames) { frame ->
            // Сумма каналов кадра.
            var sum = 0
            for (channel in 0 until wav.channels) {
                sum += buffer.getShort(wav.start + (frame * wav.channels + channel) * SAMPLE_BYTES)
            }
            (sum / wav.channels).toShort()
        }
    }

    /** Линейный пересчёт отсчётов [samples] с частоты [rate] на [TARGET_RATE]; результат — байты PCM16. */
    private fun resample(samples: ShortArray, rate: Int): ByteArray? {
        if (samples.isEmpty()) return null
        // Число отсчётов результата и шаг по исходному звуку.
        val count = (samples.size.toLong() * TARGET_RATE / rate).toInt()
        val out = ByteBuffer.allocate(count * SAMPLE_BYTES).order(ByteOrder.LITTLE_ENDIAN)
        val step = rate.toDouble() / TARGET_RATE
        for (index in 0 until count) {
            // Позиция в исходном звуке и соседние отсчёты для линейной интерполяции.
            val position = index * step
            val left = position.toInt().coerceAtMost(samples.lastIndex)
            val right = (left + 1).coerceAtMost(samples.lastIndex)
            val fraction = position - left
            out.putShort((samples[left] * (1 - fraction) + samples[right] * fraction).toInt().toShort())
        }
        return out.array()
    }
}
