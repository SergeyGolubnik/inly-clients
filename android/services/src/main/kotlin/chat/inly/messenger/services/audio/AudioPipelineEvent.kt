/*
 * AudioPipelineEvent.kt
 * Inly Android · Services · Звук
 *
 * Что делает: перечисляет то, что конвейер звука сообщает движку: звук оборвался.
 * Зачем: движок читает события потоком, а не колбэками, которые на iOS приходили на главном потоке.
 * Связи: отдаёт AudioPipeline.events. Аналог на iOS — `onInterrupted`.
 */

package chat.inly.messenger.services.audio

/** Событие конвейера звука. */
internal sealed interface AudioPipelineEvent {
    /**
     * Звук оборвался не по просьбе приложения; конвейер уже остановлен.
     *
     * @property reason причина.
     */
    data class Interrupted(val reason: AudioInterruption) : AudioPipelineEvent
}
