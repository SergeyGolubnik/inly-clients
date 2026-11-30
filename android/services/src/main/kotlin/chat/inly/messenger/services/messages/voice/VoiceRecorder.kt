/*
 * VoiceRecorder.kt
 * Inly Android · Services · Сообщения · Голос
 *
 * Что делает: записывает голосовое в файл AAC (m4a, моно, 32 кбит/с, 24 кГц): начать, остановить (файл и длительность),
 * отменить; сколько записано — для композера; предел — 15 минут.
 * Зачем: голосовые «как в WhatsApp» (ADR-0037 iOS); запись идёт со встроенного микрофона, без Bluetooth SCO: гарнитура
 * переключала маршрут посреди записи и она обрывалась (ERR-0236 iOS); конвейер разговора (`LiveAudioPipeline`)
 * не используется — он держит только маршрут, фокус и гарнитуру звонка.
 * Связи: реализует AndroidVoiceRecorder; пользуется ViewModel чата; результат принимает AttachmentPreparer.voice.
 */

package chat.inly.messenger.services.messages.voice

import kotlinx.coroutines.flow.StateFlow

/** Запись голосового. */
public interface VoiceRecorder {
    /** Состояние записи. */
    public val state: StateFlow<VoiceRecordingState>

    /** Начинает запись; `false` — микрофон недоступен (занят звонком, разговором или отказал). */
    public fun start(): Boolean

    /** Останавливает запись и отдаёт файл; `null` — записи не было или она слишком короткая. */
    public fun stop(): VoiceRecord?

    /** Отменяет запись: файл удаляется. */
    public fun cancel()
}
