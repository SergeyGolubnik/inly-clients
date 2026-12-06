/*
 * FakeVideoNoteRecorder.kt
 * Inly Android · Services · Тестовые двойники
 *
 * Что делает: запись видеокружка без камеры: журнал вызовов, заданный результат `stop`, состояние задаёт тест.
 * Зачем: тесты экрана чата (C-0054) проверяют жест записи и отправку без CameraX.
 * Связи: реализует VideoNoteRecorder; кладётся в ChatServices.videoNotes тестов.
 */

package chat.inly.messenger.services.testing

import chat.inly.messenger.services.messages.videonote.VideoNoteHost
import chat.inly.messenger.services.messages.videonote.VideoNoteRecord
import chat.inly.messenger.services.messages.videonote.VideoNoteRecorder
import chat.inly.messenger.services.messages.videonote.VideoNoteRecordingState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import java.io.File

/** Двойник записи кружка. */
public class FakeVideoNoteRecorder : VideoNoteRecorder {
    /** Состояние записи; тест может задать его напрямую (например `limitReached`). */
    public val mutableState: MutableStateFlow<VideoNoteRecordingState> = MutableStateFlow(VideoNoteRecordingState())

    /** Состояние только для чтения. */
    override val state: StateFlow<VideoNoteRecordingState> = mutableState

    /** Камера и микрофон доступны. */
    public var available: Boolean = true

    /** Что вернёт `stop`; `null` — запись слишком короткая. */
    public var result: VideoNoteRecord? = VideoNoteRecord(File("/fake/note.mp4"), DURATION)

    /** Журнал: start, switch, stop, cancel. */
    public val calls: MutableList<String> = mutableListOf()

    /** Окно последнего `start`. */
    public var host: VideoNoteHost? = null

    override suspend fun start(host: VideoNoteHost): Boolean {
        calls += "start"
        this.host = host
        if (available) mutableState.value = VideoNoteRecordingState(isRecording = true)
        return available
    }

    override fun switchCamera() {
        calls += "switch"
        mutableState.update { it.copy(frontCamera = !it.frontCamera) }
    }

    override suspend fun stop(): VideoNoteRecord? {
        calls += "stop"
        mutableState.value = VideoNoteRecordingState()
        return result
    }

    override fun cancel() {
        calls += "cancel"
        mutableState.value = VideoNoteRecordingState()
    }

    /** Значения двойника. */
    public companion object {
        /** Длительность записи по умолчанию, мс. */
        public const val DURATION: Int = 4_000
    }
}
