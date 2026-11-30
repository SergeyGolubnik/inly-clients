/*
 * AndroidVoiceRecorder.kt
 * Inly Android · Services · Сообщения · Голос
 *
 * Что делает: записывает голосовое через MediaRecorder: встроенный микрофон, AAC в MPEG-4, моно, 24 кГц, 32 кбит/с,
 * предел 15 минут; таймер обновляется раз в 200 мс; длительность — по метаданным файла.
 * Зачем: меньше трафика и места на сервере (ADR-0037 iOS); сервер принимает `audio/mp4` и узнаёт его по сигнатуре
 * контейнера.
 * Связи: реализует VoiceRecorder; разрешение `RECORD_AUDIO` просит экран чата; проверяется на эмуляторе.
 */

package chat.inly.messenger.services.messages.voice

import android.content.Context
import android.media.MediaMetadataRetriever
import android.media.MediaRecorder
import android.os.Build
import chat.inly.messenger.core.logging.AppLog
import chat.inly.messenger.core.util.Clock
import chat.inly.messenger.models.messages.MessagesTuning
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File
import java.io.IOException
import java.util.UUID

/**
 * Запись голосового на Android.
 *
 * @property context контекст приложения: кэш для временного файла.
 * @property scope область приложения: в ней идёт таймер.
 * @property clock монотонные часы: длительность, если метаданные файла не прочитались.
 */
internal class AndroidVoiceRecorder(
    private val context: Context,
    private val scope: CoroutineScope,
    private val clock: Clock,
) : VoiceRecorder {
    /** Состояние записи. */
    private val _state = MutableStateFlow(VoiceRecordingState())

    /** Состояние записи только для чтения. */
    override val state: StateFlow<VoiceRecordingState> = _state.asStateFlow()

    /** Идущая запись: рекордер, файл и время старта; `null` — записи нет. */
    private var current: Session? = null

    /** Таймер записи. */
    private var ticker: Job? = null

    /**
     * Идущая запись.
     *
     * @property recorder рекордер.
     * @property file временный файл.
     * @property startedAt время старта по монотонным часам, мс.
     */
    private class Session(val recorder: MediaRecorder, val file: File, val startedAt: Long)

    /** Начинает запись; ошибка микрофона или файла — `false`. */
    @Suppress("TooGenericExceptionCaught") // MediaRecorder.start бросает RuntimeException при занятом микрофоне
    override fun start(): Boolean {
        if (current != null) return false
        // Файл записи в кэше приложения.
        val file = File(context.cacheDir, "voice-${UUID.randomUUID()}.m4a")
        val recorder = newRecorder()
        return try {
            configure(recorder, file)
            recorder.prepare()
            recorder.start()
            current = Session(recorder, file, clock.nowMillis())
            _state.value = VoiceRecordingState(isRecording = true)
            startTicker()
            true
        } catch (error: IOException) {
            AppLog.note("голосовое: микрофон недоступен (${error.javaClass.simpleName})")
            discard(recorder, file)
            false
        } catch (error: IllegalStateException) {
            AppLog.note("голосовое: запись не началась (${error.javaClass.simpleName})")
            discard(recorder, file)
            false
        } catch (error: RuntimeException) {
            AppLog.note("голосовое: рекордер отказал (${error.javaClass.simpleName})")
            discard(recorder, file)
            false
        }
    }

    /** Останавливает запись; слишком короткая запись и ошибка рекордера дают `null`. */
    @Suppress("TooGenericExceptionCaught") // MediaRecorder.stop бросает RuntimeException, если звука не записано
    override fun stop(): VoiceRecord? {
        // Идущая запись.
        val session = current ?: return null
        reset()
        // Длительность по часам: запасная, если метаданные файла не прочитаются.
        val elapsed = (clock.nowMillis() - session.startedAt).toInt()
        val stopped = try {
            session.recorder.stop()
            true
        } catch (error: RuntimeException) {
            AppLog.note("голосовое: запись слишком короткая (${error.javaClass.simpleName})")
            false
        }
        session.recorder.release()
        // Длительность файла: короче порога — случайное касание.
        val duration = if (stopped) durationOf(session.file) ?: elapsed else 0
        if (!stopped || duration < MessagesTuning.VOICE_MIN_MILLIS) {
            session.file.delete()
            return null
        }
        return VoiceRecord(session.file, duration)
    }

    /** Отменяет запись и удаляет файл. */
    override fun cancel() {
        // Идущая запись.
        val session = current ?: return
        reset()
        discard(session.recorder, session.file)
    }

    /** Рекордер: с контекстом с Android 12, без него — раньше. */
    private fun newRecorder(): MediaRecorder =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(context)
        } else {
            @Suppress("DEPRECATION") // конструктор без контекста — единственный до Android 12
            MediaRecorder()
        }

    /** Параметры записи: встроенный микрофон, AAC, моно, 24 кГц, 32 кбит/с. */
    private fun configure(recorder: MediaRecorder, file: File) {
        recorder.setAudioSource(MediaRecorder.AudioSource.MIC)
        recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
        recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
        recorder.setAudioChannels(1)
        recorder.setAudioSamplingRate(SAMPLE_RATE)
        recorder.setAudioEncodingBitRate(BIT_RATE)
        recorder.setMaxDuration(MessagesTuning.VOICE_MAX_SECONDS * MILLIS)
        recorder.setOutputFile(file.absolutePath)
    }

    /** Таймер: раз в 200 мс обновляет «записано». */
    private fun startTicker() {
        ticker?.cancel()
        ticker = scope.launch {
            while (true) {
                delay(TICK_MILLIS)
                // Идущая запись; закончилась — таймер останавливается.
                val running = current ?: break
                _state.value = VoiceRecordingState(
                    isRecording = true,
                    elapsedMs = clock.nowMillis() - running.startedAt,
                )
            }
        }
    }

    /** Сброс состояния записи. */
    private fun reset() {
        ticker?.cancel()
        ticker = null
        current = null
        _state.value = VoiceRecordingState()
    }

    /** Освобождает рекордер и удаляет файл. */
    private fun discard(recorder: MediaRecorder, file: File) {
        try {
            recorder.release()
        } catch (error: IllegalStateException) {
            AppLog.note("голосовое: рекордер не освобождён (${error.javaClass.simpleName})")
        }
        file.delete()
    }

    /** Длительность файла по метаданным, мс; `null` — не прочитать. */
    @Suppress("TooGenericExceptionCaught") // MediaMetadataRetriever бросает RuntimeException на любой плохой файл
    private fun durationOf(file: File): Int? {
        // Чтение метаданных записи.
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.absolutePath)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toIntOrNull()
        } catch (error: RuntimeException) {
            AppLog.note("голосовое: длительность не прочиталась (${error.javaClass.simpleName})")
            null
        } finally {
            retriever.release()
        }
    }

    /** Значения записи. */
    private companion object {
        /** Частота записи, Гц. */
        const val SAMPLE_RATE = 24_000

        /** Скорость потока, бит/с. */
        const val BIT_RATE = 32_000

        /** Миллисекунд в секунде. */
        const val MILLIS = 1_000

        /** Период таймера, мс. */
        const val TICK_MILLIS = 200L
    }
}
