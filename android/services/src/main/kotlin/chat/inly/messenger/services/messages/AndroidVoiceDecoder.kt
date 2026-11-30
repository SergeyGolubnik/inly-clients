/*
 * AndroidVoiceDecoder.kt
 * Inly Android · Services · Сообщения
 *
 * Что делает: читает запись голосового (AAC в контейнере m4a или mp4) через MediaExtractor и MediaCodec и приводит её к
 * PCM16 моно 24 кГц; всё в потоке ввода-вывода.
 * Зачем: сессия перевода принимает только PCM16 24 кГц; записи с iOS и Android — AAC.
 * Связи: реализует VoiceDecoding; пользуется PcmResampler; проверяется на эмуляторе (в юнит-тестах MediaCodec нет).
 */

package chat.inly.messenger.services.messages

import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import chat.inly.messenger.core.logging.AppLog
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Разбор записи голосового на Android.
 *
 * @property io диспетчер ввода-вывода.
 */
internal class AndroidVoiceDecoder(private val io: CoroutineDispatcher) : VoiceDecoding {
    /** Разбирает [file]; `null` — файл не разобрать. */
    override suspend fun pcm16(file: File): ByteArray? = withContext(io) {
        try {
            decode(file)
        } catch (error: IOException) {
            AppLog.note("голосовое: запись не разобрана (${error.javaClass.simpleName})")
            null
        } catch (error: IllegalStateException) {
            AppLog.note("голосовое: декодер отказал (${error.javaClass.simpleName})")
            null
        } catch (error: IllegalArgumentException) {
            AppLog.note("голосовое: формат записи не поддерживается (${error.javaClass.simpleName})")
            null
        }
    }

    /** Декодирует звуковую дорожку файла в PCM и приводит к 24 кГц моно. */
    private fun decode(file: File): ByteArray? {
        // Источник сжатых данных: файл записи.
        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(file.absolutePath)
            // Первая звуковая дорожка и её формат.
            val track = (0 until extractor.trackCount).firstOrNull { index ->
                extractor.getTrackFormat(index).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
            } ?: return null
            extractor.selectTrack(track)
            // Формат дорожки.
            val format = extractor.getTrackFormat(track)
            val mime = format.getString(MediaFormat.KEY_MIME) ?: return null
            // Декодер под тип дорожки.
            val codec = MediaCodec.createDecoderByType(mime)
            try {
                codec.configure(format, null, null, 0)
                codec.start()
                return drain(extractor, codec, format)
            } finally {
                codec.release()
            }
        } finally {
            extractor.release()
        }
    }

    /**
     * Собранный PCM и параметры звука: уточняются, когда декодер сообщит выходной формат.
     *
     * @property channels число каналов.
     * @property rate частота, Гц.
     */
    private class Decoded(var channels: Int, var rate: Int) {
        /** Собранный PCM. */
        val pcm = ByteArrayOutputStream()
    }

    /** Гонит сжатые данные через декодер и собирает PCM; частота и каналы — из формата после декодирования. */
    private fun drain(extractor: MediaExtractor, codec: MediaCodec, input: MediaFormat): ByteArray {
        // Результат, служебные данные буфера и признаки конца входа и выхода.
        val decoded = Decoded(
            input.getInteger(MediaFormat.KEY_CHANNEL_COUNT),
            input.getInteger(MediaFormat.KEY_SAMPLE_RATE),
        )
        val info = MediaCodec.BufferInfo()
        var inputDone = false
        var outputDone = false
        while (!outputDone) {
            if (!inputDone) inputDone = queueInput(extractor, codec)
            outputDone = readOutput(codec, info, decoded)
        }
        // Отсчёты из байт и приведение к 24 кГц моно.
        val shorts = ByteBuffer.wrap(decoded.pcm.toByteArray()).order(ByteOrder.nativeOrder()).asShortBuffer()
        val samples = ShortArray(shorts.remaining()).also(shorts::get)
        return PcmResampler.toMono24k(samples, decoded.channels, decoded.rate)
    }

    /** Забирает выход декодера: формат или кусок PCM; `true` — поток кончился. */
    private fun readOutput(codec: MediaCodec, info: MediaCodec.BufferInfo, decoded: Decoded): Boolean {
        // Номер выходного буфера или служебный код.
        val index = codec.dequeueOutputBuffer(info, TIMEOUT_MICROS)
        if (index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
            // Выходной формат декодера: частота и каналы известны только теперь.
            val output = codec.outputFormat
            decoded.channels = output.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            decoded.rate = output.getInteger(MediaFormat.KEY_SAMPLE_RATE)
        }
        if (index < 0) return false
        codec.getOutputBuffer(index)?.let { buffer ->
            // Кусок PCM из выходного буфера.
            val chunk = ByteArray(info.size)
            buffer.position(info.offset)
            buffer.get(chunk, 0, info.size)
            decoded.pcm.write(chunk)
        }
        codec.releaseOutputBuffer(index, false)
        return info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
    }

    /** Кладёт следующий сжатый кусок в декодер; `true` — файл кончился. */
    private fun queueInput(extractor: MediaExtractor, codec: MediaCodec): Boolean {
        // Свободный входной буфер декодера, если есть.
        val index = codec.dequeueInputBuffer(TIMEOUT_MICROS)
        val buffer = if (index >= 0) codec.getInputBuffer(index) else null
        if (buffer == null) return false
        // Размер прочитанного куска; меньше нуля — файл кончился.
        val size = extractor.readSampleData(buffer, 0)
        if (size < 0) {
            codec.queueInputBuffer(index, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
            return true
        }
        codec.queueInputBuffer(index, 0, size, extractor.sampleTime, 0)
        extractor.advance()
        return false
    }

    /** Значения разбора. */
    private companion object {
        /** Ожидание буфера декодера, микросекунды. */
        const val TIMEOUT_MICROS = 10_000L
    }
}
