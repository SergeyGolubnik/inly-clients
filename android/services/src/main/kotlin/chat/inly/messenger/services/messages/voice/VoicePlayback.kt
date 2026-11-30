/*
 * VoicePlayback.kt
 * Inly Android · Services · Сообщения · Голос
 *
 * Что делает: состояние проигрывания голосового — какое сообщение играет, играет ли, где, сколько всего, скорость.
 * Зачем: пузырь голосового показывает кнопку «Играть/Пауза», полосу прогресса и скорость 1× / 1,5× / 2×.
 * Связи: отдаёт VoicePlayer; читает ViewModel чата.
 */

package chat.inly.messenger.services.messages.voice

/**
 * Проигрывание.
 *
 * @property messageId id сообщения, чей файл загружен в плеер; `null` — плеер пуст.
 * @property isPlaying звук идёт.
 * @property positionMs позиция, мс.
 * @property durationMs длительность файла, мс.
 * @property speed скорость: 1, 1,5 или 2.
 */
public data class VoicePlayback(
    val messageId: String? = null,
    val isPlaying: Boolean = false,
    val positionMs: Int = 0,
    val durationMs: Int = 0,
    val speed: Float = 1f,
)
