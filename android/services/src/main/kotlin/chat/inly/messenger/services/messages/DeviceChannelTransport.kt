/*
 * DeviceChannelTransport.kt
 * Inly Android · Services · Сообщения
 *
 * Что делает: описывает сокет канала устройства: подключиться по адресу с токеном, слать текстовые кадры, получать
 * кадры и код закрытия.
 * Зачем: DeviceChannel проверяется на фейке без сети; боевой сокет — на OkHttp, отладочная заглушка — `--ez
 * stubBackend true`.
 * Связи: реализуют OkHttpDeviceChannelTransport, StubDeviceChannelTransport (debug) и фейк в тестах; пользуется
 * DeviceChannel; аналог на iOS — CallSignalTransport с подпротоколом канала.
 */

package chat.inly.messenger.services.messages

/** Сокет канала устройства. Колбэки слушателя приходят с любых потоков. */
internal interface DeviceChannelTransport {
    /** Слушатель событий сокета. */
    interface Listener {
        /** Сокет открыт. */
        fun onOpen()

        /** Текстовый кадр от сервера. */
        fun onText(text: String)

        /** Сокет закрыт: код закрытия WebSocket (4001 — токен, 4503 — сообщения выключены, 1006 — обрыв). */
        fun onClosed(code: Int)
    }

    /** Подключается к [url] с подпротоколами `inly-device-v1` и [token]; прежний сокет закрывается молча. */
    fun connect(url: String, token: String, listener: Listener)

    /** Отправляет текстовый кадр; `false` — сокет не принял. */
    fun sendText(text: String): Boolean

    /** Закрывает сокет без события `onClosed`. */
    fun close()
}
