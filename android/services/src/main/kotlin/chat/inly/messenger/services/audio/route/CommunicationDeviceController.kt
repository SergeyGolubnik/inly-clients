/*
 * CommunicationDeviceController.kt
 * Inly Android · Services · Маршруты звука
 *
 * Что делает: выбирает устройство связи — куда идёт разговорный звук и откуда берётся разговорный микрофон.
 * Зачем: микрофон Bluetooth-гарнитуры доступен только в режиме связи; маршрут надо включить и дождаться.
 * Связи: реализация — AndroidCommunicationDeviceController; используют проба и, с Фазы 3, звуковые конвейеры.
 */

package chat.inly.messenger.services.audio.route

/** Управление устройством связи. */
public interface CommunicationDeviceController {
    /**
     * Включает режим связи, делает [endpoint] устройством связи и ждёт подтверждения системы.
     *
     * @return `true` — маршрут включён; `false` — система отказала или не ответила вовремя.
     */
    public suspend fun select(endpoint: AudioEndpoint): Boolean

    /** Возвращает маршрут и режим звука системе; вызывать всегда, когда разговор или проверка закончились. */
    public fun clear()
}
