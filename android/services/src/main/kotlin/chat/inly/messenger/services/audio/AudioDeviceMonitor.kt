/*
 * AudioDeviceMonitor.kt
 * Inly Android · Services · Звук
 *
 * Что делает: описывает наблюдение за набором звуковых устройств: гарнитуру подключили или отключили.
 * Зачем: разговор следует за маршрутом — гарнитура ушла посреди разговора, и он продолжается на телефоне, а не
 * в тихом разговорном динамике; логика реакции проверяется фейком.
 * Связи: реализация — AndroidAudioDeviceMonitor; пользуется LiveAudioPipeline. Какие устройства есть сейчас,
 * отвечает AudioRouting.
 */

package chat.inly.messenger.services.audio

import kotlinx.coroutines.flow.Flow

/** Наблюдение за подключением и отключением звуковых устройств. */
internal fun interface AudioDeviceMonitor {
    /** Поток уведомлений «набор устройств изменился»; подписка живёт, пока поток собирают. */
    fun changes(): Flow<Unit>
}
