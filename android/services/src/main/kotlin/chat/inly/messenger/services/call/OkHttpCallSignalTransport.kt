/*
 * OkHttpCallSignalTransport.kt
 * Inly Android · Services · Звонки
 *
 * Что делает: держит WebSocket звонка на OkHttp: подключается с подпротоколами `inly-call-v1, <токен>` (токен не в
 * адресе — не попадает в журналы сервера), отправляет текстовые команды, отдаёт слушателю сигналы сервера и код
 * закрытия; повторное `connect` открывает новый сокет, прежний закрывается молча. Бинарных кадров нет: по сокету идёт
 * только сигналинг (ADR-033).
 * Зачем: сигналинг звонка идёт по этому сокету через Cloudflare и nginx (ERR-0202 iOS: на проде сначала не пускал
 * WebSocket); проверка связи каждые 20 с находит обрыв без закрытия (пропал Wi‑Fi) за секунды, а не за минуты.
 * Связи: реализует CallSignalTransport; пользуется CallSignalClient; HTTP-клиент общий на приложение; тест — на
 * локальном WebSocket (OkHttpCallSignalTransportTest).
 */

package chat.inly.messenger.services.call

import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.util.concurrent.TimeUnit

/**
 * Транспорт реле на WebSocket OkHttp.
 *
 * @property client HTTP-клиент, общий для всех звонков (см. [newClient]).
 */
internal class OkHttpCallSignalTransport(private val client: OkHttpClient) : CallSignalTransport {
    /** Замок: сокет меняется при переподключении, читается с потока отправки. */
    private val lock = Any()

    /** Текущий сокет; `null` — не подключались или закрыто. Под замком. */
    private var socket: WebSocket? = null

    /** Подключается; прежний сокет закрывается молча (его события слушателю уже не нужны). */
    override fun connect(url: String, token: String, listener: CallSignalTransport.Listener) {
        // Рукопожатие: подпротокол и токен устройства вторым значением.
        val request = Request.Builder()
            .url(url)
            .header("Sec-WebSocket-Protocol", "${CallTuning.RELAY_PROTOCOL}, $token")
            .build()
        // Сокет этого подключения; слушатель знает его, чтобы не принять события прежнего.
        val holder = SocketHolder()
        val previous = synchronized(lock) {
            // Прежний сокет: после замены его закрывают вне замка.
            val old = socket
            holder.socket = client.newWebSocket(request, Listener(holder, listener))
            socket = holder.socket
            old
        }
        previous?.cancel()
    }

    /** Отправляет текстовый кадр. */
    override fun sendText(text: String): Boolean = synchronized(lock) { socket }?.send(text) ?: false

    /** Закрывает сокет: сервер получает обычное закрытие. */
    override fun close() {
        // Сокет, который закрываем; снимается под замком, закрывается вне его.
        val target = synchronized(lock) {
            // Текущий сокет перед снятием.
            val old = socket
            socket = null
            old
        }
        target?.close(NORMAL_CLOSURE, null)
    }

    /** Ссылка на сокет подключения: колбэки сверяют её с текущей. */
    private class SocketHolder {
        /** Сокет подключения. */
        @Volatile
        var socket: WebSocket? = null
    }

    /**
     * Колбэки сокета на потоках OkHttp.
     *
     * @property holder сокет этого подключения.
     * @property target слушатель клиента реле.
     */
    private inner class Listener(
        private val holder: SocketHolder,
        private val target: CallSignalTransport.Listener,
    ) : WebSocketListener() {
        /** Закрытие уже передано слушателю: второе (отказ после закрытия сервером) не нужно. */
        @Volatile
        private var finished = false

        /** Подключение ещё текущее: после `connect` и `close` запоздавшие события не передаются. */
        private fun current(): Boolean = synchronized(lock) { socket === holder.socket && socket != null }

        /** Передаёт закрытие слушателю один раз. */
        private fun finish(code: Int, reason: String) {
            if (finished) return
            finished = true
            target.onClosed(code, reason)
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
            if (current()) finish(code, reason)
        }

        /** Сеть или рукопожатие отказали: статус рукопожатия 401/403 — как «токен не принят» (4001). */
        override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
            if (!current()) return
            // Код закрытия по статусу рукопожатия: сервер до рукопожатия отвечает HTTP-статусом (404 — звонки
            // выключены).
            val code = when (response?.code) {
                HTTP_UNAUTHORIZED, HTTP_FORBIDDEN -> CODE_BAD_TOKEN
                HTTP_NOT_FOUND -> CODE_CALLS_OFF
                else -> CODE_ABNORMAL
            }
            finish(code, t.javaClass.simpleName)
        }
    }

    /** Значения транспорта и его HTTP-клиент. */
    companion object {
        /** Код обычного закрытия WebSocket. */
        private const val NORMAL_CLOSURE = 1000

        /** Код обрыва без закрытия. */
        private const val CODE_ABNORMAL = 1006

        /** Код «токен не принят» — как закрытие сервера 4001. */
        private const val CODE_BAD_TOKEN = 4001

        /** Код «звонки выключены» — как закрытие сервера 4503. */
        private const val CODE_CALLS_OFF = 4503

        /** HTTP-статус «не авторизован». */
        private const val HTTP_UNAUTHORIZED = 401

        /** HTTP-статус «запрещено». */
        private const val HTTP_FORBIDDEN = 403

        /** HTTP-статус «не найдено»: на старом хосте реле — 404 до рукопожатия. */
        private const val HTTP_NOT_FOUND = 404

        /** Срок закрытия сокета, секунды. */
        private const val CLOSE_TIMEOUT_SECONDS = 8L

        /** HTTP-клиент для сокетов реле: один на приложение. */
        fun newClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(CallTuning.CONNECT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .callTimeout(CallTuning.CONNECT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .webSocketCloseTimeout(CLOSE_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .pingInterval(CallTuning.PING_INTERVAL_SECONDS, TimeUnit.SECONDS)
            .build()
    }
}
