/*
 * FakeVoicePlayer.kt
 * Inly Android · Services · Тестовые фейки
 *
 * Что делает: проигрывание голосовых для тестов: запоминает, что включали, держит состояние.
 * Зачем: ViewModel чата проверяется без MediaPlayer.
 * Связи: подменяет VoicePlayer; боевая реализация — AndroidVoicePlayer (внутри :services).
 */

package chat.inly.messenger.services.testing

import chat.inly.messenger.services.messages.voice.VoicePlayback
import chat.inly.messenger.services.messages.voice.VoicePlayer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.File

/** Плеер голосовых в памяти. */
public class FakeVoicePlayer : VoicePlayer {
    /** Состояние; тест может задать его напрямую. */
    public val mutableState: MutableStateFlow<VoicePlayback> = MutableStateFlow(VoicePlayback())

    /** Состояние только для чтения. */
    override val state: StateFlow<VoicePlayback> = mutableState

    /** Журнал: toggle, seek, speed, stop. */
    public val calls: MutableList<String> = mutableListOf()

    /** Включение или пауза. */
    override fun toggle(messageId: String, file: File) {
        calls += "toggle:$messageId"
        // Состояние до переключения.
        val now = mutableState.value
        mutableState.value =
            if (now.messageId == messageId) now.copy(isPlaying = !now.isPlaying) else VoicePlayback(messageId, true)
    }

    /** Перемотка. */
    override fun seek(positionMs: Int) {
        calls += "seek:$positionMs"
    }

    /** Скорость. */
    override fun cycleSpeed() {
        calls += "speed"
    }

    /** Остановка. */
    override fun stop() {
        calls += "stop"
        mutableState.value = VoicePlayback()
    }
}
