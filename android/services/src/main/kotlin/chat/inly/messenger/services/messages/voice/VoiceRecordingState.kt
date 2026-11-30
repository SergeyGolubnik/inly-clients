/*
 * VoiceRecordingState.kt
 * Inly Android · Services · Сообщения · Голос
 *
 * Что делает: состояние записи голосового — идёт ли запись и сколько записано.
 * Зачем: композер чата показывает красную точку и таймер, пока кнопка микрофона удерживается.
 * Связи: отдаёт VoiceRecorder; читает ViewModel чата.
 */

package chat.inly.messenger.services.messages.voice

/**
 * Состояние записи.
 *
 * @property isRecording запись идёт.
 * @property elapsedMs сколько записано, мс.
 */
public data class VoiceRecordingState(val isRecording: Boolean = false, val elapsedMs: Long = 0L)
