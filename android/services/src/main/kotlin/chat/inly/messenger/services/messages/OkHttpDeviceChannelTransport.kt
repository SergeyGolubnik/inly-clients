/*
 * OkHttpDeviceChannelTransport.kt
 * Inly Android · Services · Сообщения
 *
 * Что делает: держит WebSocket канала устройства на OkHttp: подключается с подпротоколами `inly-device-v1, <токен>`
 * (токен не в адресе — не попадает в журналы сервера), отдаёт слушателю кадры и код закрытия; ping каждые 20 с находит
 * обрыв без закрытия (пропал Wi‑Fi) за секунды.
 * Зачем: «печатает…», «в сети» и «забери ленту» без опроса сервера.
 * Связи: реализует DeviceChannelTransport; пользуется DeviceChannel; HTTP-клиент общий с реле звонков.
 */

package chat.inly.messenger.services.messages

import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener

/**
 * Транспорт канала на WebSocket OkHttp.
 *
 * @property client HTTP-клиент для сокетов, общий на приложение.
 */
internal class OkHttpDeviceChannelTransport(private val client: OkHttpClient) : DeviceChannelTransport {
    /** Замок: сокет меняется при переподключении, читается с потока отправки. */
    private val lock = Any()

    /** Текущий сокет; `null` — не подключались или закрыто. Под замком. */
    private var socket: WebSocket? = null

    /** Подключается; прежний сокет закрывается молча. */
    override fun connect(url: String, token: String, listener: DeviceChannelTransport.Listener) {
        // Рукопожатие: подпротокол и токен устройства вторым значением.
        val request = Request.Builder()
            .url(url)
            .header("Sec-WebSocket-Protocol", "$PROTOCOL, $token")
            .build()
        // Ссылка на сокет этого подключения: события прежних подключений отбрасываются.
        val holder = SocketHolder()
        val previous = synchronized(lock) {
            // Прежний сокет: после замены его закрывают вне замка.
            val old = socket
            holder.socket = client.newWebSocket(request, Events(holder, listener))
            socket = holder.socket
            old
        }
        previous?.cancel()
    }

    /** Отправляет текстовый кадр. */
    override fun sendText(text: String): Boolean = synchronized(lock) { socket }?.send(text) ?: false

    /** Закрывает сокет. */
    override fun close() {
        // Сокет, который закрываем; снимается под замком, закрывается вне его.
        val target = synchronized(lock) {
            // Сокет до снятия.
            val old = socket
            socket = null
            old
        }
        target?.close(NORMAL_CLOSURE, null)
    }

    /** Ссылка на сокет подключения. */
    private class SocketHolder {
        /** Сокет подключения. */
        @Volatile
        var socket: WebSocket? = null
    }

    /**
     * Колбэки сокета на потоках OkHttp.
     *
     * @property holder сокет этого подключения.
     * @property target слушатель канала.
     */
    private inner class Events(
        private val holder: SocketHolder,
        private val target: DeviceChannelTransport.Listener,
    ) : WebSocketListener() {
        /** Закрытие уже передано слушателю: второе (отказ после закрытия сервером) не нужно. */
        @Volatile
        private var finished = false

        /** Подключение ещё текущее: после `connect` и `close` запоздавшие события не передаются. */
        private fun current(): Boolean = synchronized(lock) { socket === holder.socket && socket != null }

        /** Передаёт закрытие слушателю один раз. */
        private fun finish(code: Int) {
            if (finished) return
            finished = true
            target.onClosed(code)
        }

        /** Сокет открылся. */
        override fun onOpen(webSocket: WebSocket, response: Response) {
            if (current()) target.onOpen()
        }

        /** Текстовый кадр. */
        override fun onMessage(webSocket: WebSocket, text: String) {
            if (current()) target.onText(text)
        }

        /** Сервер закрывает сокет: закрытие подтверждается, причина — код сервера. */
        override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
            webSocket.close(NORMAL_CLOSURE, null)
            if (current()) finish(code)
        }

        /** Сеть или рукопожатие отказали: статус 401/403 — как «токен не принят» (4001), 404 — «выключено» (4503). */
        override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
            if (!current()) return
            finish(
                when (response?.code) {
                    HTTP_UNAUTHORIZED, HTTP_FORBIDDEN -> CODE_BAD_TOKEN
                    HTTP_NOT_FOUND -> CODE_MESSAGES_OFF
                    else -> CODE_ABNORMAL
                },
            )
        }
    }

    /** Значения транспорта и его HTTP-клиент. */
    companion object {
        /** Подпротокол канала устройства. */
        private const val PROTOCOL = "inly-device-v1"

        /** Код обычного закрытия WebSocket. */
        private const val NORMAL_CLOSURE = 1000

        /** Код обрыва без закрытия. */
        private const val CODE_ABNORMAL = 1006

        /** Код «токен не принят». */
        private const val CODE_BAD_TOKEN = 4001

        /** Код «сообщения выключены». */
        private const val CODE_MESSAGES_OFF = 4503

        /** HTTP-статус «не авторизован». */
        private const val HTTP_UNAUTHORIZED = 401

        /** HTTP-статус «запрещено». */
        private const val HTTP_FORBIDDEN = 403

        /** HTTP-статус «не найдено»: маршрута канала на старом сервере нет. */
        private const val HTTP_NOT_FOUND = 404

        /** Срок подключения, секунды. */
        private const val CONNECT_TIMEOUT_SECONDS = 15L

        /** Проверка связи, секунды. */
        private const val PING_SECONDS = 20L

        /** HTTP-клиент для сокета канала: один на приложение. */
        fun newClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(CONNECT_TIMEOUT_SECONDS, java.util.concurrent.TimeUnit.SECONDS)
            .pingInterval(PING_SECONDS, java.util.concurrent.TimeUnit.SECONDS)
            .build()
    }
}
