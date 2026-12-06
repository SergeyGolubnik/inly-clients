/*
 * VideoNoteRecorder.kt
 * Inly Android · Services · Сообщения · Видеокружки
 *
 * Что делает: запись видеокружка (C-0054, ADR-074) — камера и микрофон в файл MP4: начать с предпросмотром в окне
 * экрана, сменить камеру посреди записи, остановить (файл и длительность), отменить; сколько записано — для композера;
 * предел — [MessagesTuning.VIDEO_NOTE_MAX_SECONDS], дальше экран отправляет сам (`limitReached`).
 * Зачем: кружки «как в Telegram» по образцу голосовых (VoiceRecorder); квадрат 400 px делает
 * AttachmentPreparer.videoNote уже после записи.
 * Связи: реализует AndroidVideoNoteRecorder; окно предпросмотра — AndroidVideoNoteHost; на десктопе записи нет
 * (`ChatServices.videoNotes` = null); результат принимает AttachmentPreparer.videoNote.
 */

package chat.inly.messenger.services.messages.videonote

import chat.inly.messenger.models.messages.MessagesTuning
import kotlinx.coroutines.flow.StateFlow
import java.io.File

/** Окно предпросмотра камеры на экране; на Android — AndroidVideoNoteHost (жизненный цикл и PreviewView). */
public interface VideoNoteHost

/**
 * Состояние записи кружка.
 *
 * @property isRecording запись идёт.
 * @property elapsedMs сколько записано, мс.
 * @property frontCamera снимает фронтальная камера.
 * @property limitReached записано [MessagesTuning.VIDEO_NOTE_MAX_SECONDS] — экран останавливает и отправляет.
 */
public data class VideoNoteRecordingState(
    val isRecording: Boolean = false,
    val elapsedMs: Long = 0L,
    val frontCamera: Boolean = true,
    val limitReached: Boolean = false,
)

/**
 * Готовая запись кружка.
 *
 * @property file временный файл записи (MP4, кадр камеры как есть — квадрат делает AttachmentPreparer.videoNote).
 * @property durationMs длительность, мс.
 */
public data class VideoNoteRecord(val file: File, val durationMs: Int)

/** Запись видеокружка. */
public interface VideoNoteRecorder {
    /** Состояние записи. */
    public val state: StateFlow<VideoNoteRecordingState>

    /**
     * Включает камеру с предпросмотром в [host] и начинает запись (фронтальная камера); `false` — камера или микрофон
     * недоступны (нет разрешения, заняты звонком, сбой камеры). Вызывать с главного потока.
     */
    public suspend fun start(host: VideoNoteHost): Boolean

    /** Меняет камеру (фронт ↔ тыл), запись не прерывается. */
    public fun switchCamera()

    /** Останавливает запись, выключает камеру, отдаёт файл; `null` — записи нет, сорвалась или короче минимума. */
    public suspend fun stop(): VideoNoteRecord?

    /** Отменяет запись: камера выключается, файл удаляется. */
    public fun cancel()
}
