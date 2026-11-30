/*
 * AudioEndpoint.kt
 * Inly Android · Services · Маршруты звука
 *
 * Что делает: описывает одну звуковую точку — микрофон или выход.
 * Зачем: снимок устройства без ссылок на Android: его можно хранить, сравнивать и создавать в тестах.
 * Связи: строится из AudioDeviceInfo в AudioDeviceMapping; используют AudioRouting, проба и её отчёт.
 */

package chat.inly.messenger.services.audio.route

/**
 * Звуковая точка: вход (микрофон) или выход (динамик, наушники).
 *
 * @property id номер устройства в системе; при переподключении меняется.
 * @property kind вид точки.
 * @property name имя устройства, как его называет система; у Bluetooth — имя гарнитуры.
 * @property address адрес: у Bluetooth — MAC (без разрешения на Bluetooth — обезличенный),
 * у встроенных микрофонов — место («bottom», «back»), у остальных обычно пусто.
 * @property isInput `true` — вход, `false` — выход.
 */
public data class AudioEndpoint(
    val id: Int,
    val kind: AudioEndpointKind,
    val name: String,
    val address: String,
    val isInput: Boolean,
)
