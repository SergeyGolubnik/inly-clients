/*
 * VoicePlayer.kt
 * Inly Android · Services · Сообщения · Голос
 *
 * Что делает: проигрывает голосовые сообщения: один плеер на приложение — запуск нового останавливает прежнее;
 * пауза и продолжение, перемотка, скорость 1× / 1,5× / 2×.
 * Зачем: голосовые «как в WhatsApp»; проигрывание не трогает конвейер разговора (он заморожен): во время разговора,
 * перевода и звонка чат сам запрещает запись и проигрывание (`chat_voice_busy`).
 * Связи: реализует AndroidVoicePlayer; пользуется ViewModel чата; аналог на iOS — VoicePlayer.swift.
 */

package chat.inly.messenger.services.messages.voice

import kotlinx.coroutines.flow.StateFlow
import java.io.File

/** Проигрывание голосовых. */
public interface VoicePlayer {
    /** Состояние проигрывания. */
    public val state: StateFlow<VoicePlayback>

    /** Играет файл [file] сообщения [messageId]: другое сообщение — начать, то же — пауза или продолжение. */
    public fun toggle(messageId: String, file: File)

    /** Перематывает текущее сообщение на позицию [positionMs]. */
    public fun seek(positionMs: Int)

    /** Переключает скорость по кругу: 1× → 1,5× → 2× → 1×. */
    public fun cycleSpeed()

    /** Останавливает проигрывание и освобождает плеер. */
    public fun stop()
}
