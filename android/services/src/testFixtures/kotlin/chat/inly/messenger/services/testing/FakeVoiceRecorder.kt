/*
 * FakeVoiceRecorder.kt
 * Inly Android · Services · Тестовые фейки
 *
 * Что делает: запись голосового для тестов: «записывает» по команде, отдаёт заданную запись или `null`.
 * Зачем: ViewModel чата проверяется без микрофона.
 * Связи: подменяет VoiceRecorder; боевая реализация — AndroidVoiceRecorder (внутри :services).
 */

package chat.inly.messenger.services.testing

import chat.inly.messenger.services.messages.voice.VoiceRecord
import chat.inly.messenger.services.messages.voice.VoiceRecorder
import chat.inly.messenger.services.messages.voice.VoiceRecordingState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.File

/** Запись голосового в памяти. */
public class FakeVoiceRecorder : VoiceRecorder {
    /** Состояние записи; тест может задать его напрямую. */
    public val mutableState: MutableStateFlow<VoiceRecordingState> = MutableStateFlow(VoiceRecordingState())

    /** Состояние только для чтения. */
    override val state: StateFlow<VoiceRecordingState> = mutableState

    /** Микрофон доступен. */
    public var available: Boolean = true

    /** Что вернёт `stop`; `null` — запись слишком короткая. */
    public var result: VoiceRecord? = VoiceRecord(File("/fake/voice.m4a"), DURATION)

    /** Журнал: start, stop, cancel. */
    public val calls: MutableList<String> = mutableListOf()

    /** Начало записи. */
    override fun start(): Boolean {
        calls += "start"
        if (available) mutableState.value = VoiceRecordingState(isRecording = true)
        return available
    }

    /** Конец записи. */
    override fun stop(): VoiceRecord? {
        calls += "stop"
        mutableState.value = VoiceRecordingState()
        return result
    }

    /** Отмена. */
    override fun cancel() {
        calls += "cancel"
        mutableState.value = VoiceRecordingState()
    }

    /** Значения фейка. */
    public companion object {
        /** Длительность записи по умолчанию, мс. */
        public const val DURATION: Int = 3_000
    }
}
