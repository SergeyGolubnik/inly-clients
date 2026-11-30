/*
 * DeviceChannelTicket.kt
 * Inly Android · Services · Сообщения
 *
 * Что делает: адрес канала устройства (`wss://…/v1/ws`) и токен устройства для подпротокола.
 * Зачем: DeviceChannel берёт билет заново при каждом подключении: токен может смениться после регистрации.
 * Связи: собирает ServicesGraph из адреса сервера и токена HttpBackendClient; читает DeviceChannel.
 */

package chat.inly.messenger.services.messages

/**
 * Билет канала устройства.
 *
 * @property url адрес WebSocket.
 * @property token токен устройства.
 */
internal data class DeviceChannelTicket(val url: String, val token: String) {
    /** Адрес канала по адресу сервера. */
    companion object {
        /** Билет по адресу сервера [baseUrl] (`https` → `wss`, `http` → `ws`) и токену [token]. */
        fun of(baseUrl: String, token: String, path: String): DeviceChannelTicket {
            // Адрес без закрывающей косой черты.
            val base = baseUrl.trimEnd('/')
            val socket = when {
                base.startsWith("https://") -> "wss://" + base.removePrefix("https://")
                base.startsWith("http://") -> "ws://" + base.removePrefix("http://")
                else -> base
            }
            return DeviceChannelTicket("$socket/$path", token)
        }
    }
}
