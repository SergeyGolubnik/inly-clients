/*
 * AudioPipeline.kt
 * Inly Android · Services · Звук
 *
 * Что делает: описывает маршрут, фокус и гарнитуру звука звонка: куда играет и откуда пишет разговор, есть ли
 * гарнитура, взял ли звук фокус системы.
 * Зачем: движок звонка работает с интерфейсом, а в тестах его заменяет фейк (.tech/conventions.md §3).
 * Связи: реализация — LiveAudioPipeline. Сам звук ведёт WebRTC (ADR-015), конвейер его не касается.
 *
 * Все методы вызываются с главного потока (на iOS — @MainActor).
 */

package chat.inly.messenger.services.audio

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

/** Звук одного разговора: маршрут, фокус и гарнитура. */
internal interface AudioPipeline {
    /** Состояние: запущен ли звук, маршрут, гарнитура. */
    val state: StateFlow<AudioPipelineState>

    /** События: звук оборвался. Приходят только подписанному получателю. */
    val events: Flow<AudioPipelineEvent>

    /**
     * Берёт фокус звука и включает маршрут.
     *
     * @param ownsFocus звук сам берёт и возвращает фокус; `false` — фокус держит система (самоуправляемый звонок
     * Telecom держит его за звонок, и свой запрос получил бы отказ): конвейер его не просит, не слушает потерю и не
     * возвращает.
     * @return `null` — звук запущен; иначе причина отказа (всё занятое уже освобождено).
     */
    suspend fun start(
        preference: AudioInputPreference = AudioInputPreference.HEADSET_FIRST,
        ownsFocus: Boolean = true,
    ): AudioPipelineError?

    /** Возвращает маршрут и фокус системе. Безопасно вызывать повторно. */
    fun stop()

    /**
     * Переключает идущий звук на другой маршрут (меню «Звук» в звонке): телефон у уха, динамик, гарнитура. Запись и
     * дорожка идут за устройством связи сами, стенд не пересобирается.
     *
     * @return `false` — звук не запущен или система маршрут не включила (звук остаётся на прежнем).
     */
    suspend fun changeRoute(preference: AudioInputPreference): Boolean
}
