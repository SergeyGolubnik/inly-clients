/*
 * CallSignalClient.kt
 * Inly Android · Services · Звонки
 *
 * Что делает: клиент сокета звонка — только сигналинг: подключение с токеном устройства, команды серверу (микрофон,
 * удержание, отбой, сигналы видео) и разбор сигналов сервера, переподключение при обрыве (0,5 / 1 / 2 / 4 с, в пределах
 * 30 с — как grace на сервере) тем же токеном; отказ сервера по коду (4001 токен, 4004 звонок закончен, 4009 занят,
 * 4503 выключено) — без повторов.
 * Зачем: обрыв сокета не рвёт звонок (план «Общение» §4.2 «Ноги»); звук и видео идут в WebRTC (ADR-015), а по сокету
 * собеседнику бинарные кадры не пересылаются — это только сигналинг (ADR-033).
 * Связи: сокет — CallSignalTransport; сигналы — CallSignalParser; пользуется LiveCallEngine; тест —
 * CallSignalClientTest. Все события приходят в [scope] одной очередью, поэтому колбэки вызываются по порядку и не
 * параллельно.
 * Аналог на iOS — CallSignalClient.swift.
 */

package chat.inly.messenger.services.call

import chat.inly.messenger.core.logging.AppLog
import chat.inly.messenger.core.util.Clock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Клиент сокета звонка.
 *
 * @property transport сокет.
 * @property scope область корутин движка: в ней идут все события.
 * @property clock монотонные часы для отсчёта времени переподключения.
 * @property delaysMillis паузы перед попытками переподключения.
 * @property graceMillis сколько пытаться переподключиться.
 */
internal class CallSignalClient(
    private val transport: CallSignalTransport,
    private val scope: CoroutineScope,
    private val clock: Clock,
    private val delaysMillis: List<Long> = CallTuning.RECONNECT_DELAYS_MILLIS,
    private val graceMillis: Long = CallTuning.RECONNECT_GRACE_MILLIS,
) {
    /** События сокета по порядку: из потоков OkHttp в корутину движка. */
    private sealed interface Event {
        /**
         * Сокет открыт.
         *
         * @property generation номер подключения.
         */
        data class Opened(val generation: Int) : Event

        /**
         * Текстовый кадр.
         *
         * @property generation номер подключения.
         * @property text JSON.
         */
        data class Text(val generation: Int, val text: String) : Event

        /**
         * Сокет закрыт.
         *
         * @property generation номер подключения.
         * @property code код закрытия WebSocket.
         * @property reason причина.
         */
        data class Closed(val generation: Int, val code: Int, val reason: String) : Event
    }

    /** Очередь событий; ничего не теряется до первого чтения. */
    private val events = Channel<Event>(Channel.UNLIMITED)

    /** Состояние соединения. */
    private val _link = MutableStateFlow<CallSignalLink>(CallSignalLink.Closed)

    /** Состояние соединения только для чтения. */
    val link: StateFlow<CallSignalLink> = _link.asStateFlow()

    /** Сигнал сервера. */
    var onSignal: ((CallSignal) -> Unit)? = null

    /** Адрес и токен текущего звонка; `null` — закрыто. */
    private var target: Pair<String, String>? = null

    /** Номер подключения: события сокета прежних подключений игнорируются. */
    private var generation = 0

    /** Номер попытки переподключения. */
    private var attempt = 0

    /** Когда связь оборвалась, мс монотонных часов; `null` — на связи. */
    private var lostAtMillis: Long? = null

    /** Задача чтения очереди событий. */
    private var reader: Job? = null

    /** Отложенная попытка переподключения. */
    private var retry: Job? = null

    /** Сигналов принято от сервера. */
    var signalsReceived: Int = 0
        private set

    /** Подключается к сокету звонка. */
    fun connect(url: String, token: String) {
        target = url to token
        attempt = 0
        lostAtMillis = null
        set(CallSignalLink.Connecting)
        if (reader == null) reader = scope.launch { for (event in events) handle(event) }
        open(url, token)
    }

    /** Команда серверу; без связи теряется (повторяемые команды дублирует HTTP в движке). */
    fun send(command: CallCommand) {
        if (_link.value != CallSignalLink.Open) return
        transport.sendText(command.text)
    }

    /** Закрывает соединение (конец звонка). */
    fun close() {
        retry?.cancel()
        retry = null
        target = null
        generation += 1
        transport.close()
        reader?.cancel()
        reader = null
        set(CallSignalLink.Closed)
    }

    /** Открывает сокет нового поколения. */
    private fun open(url: String, token: String) {
        generation += 1
        // Поколение этого подключения: запоздавшие события прежних сокетов не должны его трогать.
        val mine = generation
        transport.connect(
            url,
            token,
            object : CallSignalTransport.Listener {
                override fun onOpen() {
                    events.trySend(Event.Opened(mine))
                }

                override fun onText(text: String) {
                    events.trySend(Event.Text(mine, text))
                }

                override fun onClosed(code: Int, reason: String) {
                    events.trySend(Event.Closed(mine, code, reason))
                }
            },
        )
    }

    /** Обрабатывает событие, если оно от текущего подключения. */
    private fun handle(event: Event) {
        when (event) {
            is Event.Opened -> if (event.generation == generation) opened()
            is Event.Text -> if (event.generation == generation) {
                // Сигнал сервера: незнакомый текст разбор пропускает.
                CallSignalParser.parse(event.text)?.let { signal ->
                    signalsReceived += 1
                    onSignal?.invoke(signal)
                }
            }
            is Event.Closed -> if (event.generation == generation) closed(event.code, event.reason)
        }
    }

    /** Сокет открылся. */
    private fun opened() {
        if (attempt > 0) AppLog.note("звонок: связь с сервером восстановлена (попытка $attempt)")
        attempt = 0
        lostAtMillis = null
        set(CallSignalLink.Open)
    }

    /** Сокет закрылся: отказ сервера — без повторов, обрыв — переподключение в пределах времени ожидания. */
    private fun closed(code: Int, reason: String) {
        if (target == null) return
        if (code in REFUSED_CODES || code == NORMAL_CLOSURE) {
            AppLog.note("звонок: сервер закрыл соединение ($code $reason)")
            target = null
            set(CallSignalLink.Refused(code))
            return
        }
        // Когда связь оборвалась (первый обрыв подряд запоминается).
        val lostAt = lostAtMillis ?: clock.nowMillis().also { lostAtMillis = it }
        if (clock.nowMillis() - lostAt >= graceMillis) {
            AppLog.note("звонок: связь с сервером не восстановилась за ${graceMillis / MILLIS_IN_SECOND} с")
            target = null
            set(CallSignalLink.Refused(code))
            return
        }
        set(CallSignalLink.Reconnecting)
        // Пауза перед этой попыткой.
        val pause = if (delaysMillis.isEmpty()) 0L else delaysMillis[minOf(attempt, delaysMillis.lastIndex)]
        attempt += 1
        retry?.cancel()
        retry = scope.launch {
            if (pause > 0) delay(pause)
            target?.let { (url, token) -> open(url, token) }
        }
    }

    /** Новое состояние соединения. */
    private fun set(value: CallSignalLink) {
        _link.value = value
    }

    /** Коды закрытия и пределы. */
    private companion object {
        /** Отказ сервера: коды закрытия 4xxx (токен, звонок закончен, нога занята, звонки выключены). */
        val REFUSED_CODES = 4000..4999

        /** Обычное закрытие WebSocket. */
        const val NORMAL_CLOSURE = 1000

        /** Миллисекунд в секунде. */
        const val MILLIS_IN_SECOND = 1000
    }
}
