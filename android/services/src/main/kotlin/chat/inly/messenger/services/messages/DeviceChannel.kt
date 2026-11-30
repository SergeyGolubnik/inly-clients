/*
 * DeviceChannel.kt
 * Inly Android · Services · Сообщения
 *
 * Что делает: канал устройства `/v1/ws`, пока приложение открыто: подключается с токеном, разбирает кадры в
 * DeviceChannelEvent, отправляет «печатает…», переподключается с паузами 1–30 с; отказ сервера «сообщения выключены»
 * (4503) — без повторов до следующего запуска канала.
 * Зачем: «печатает…», «в сети» и «забери ленту» без опроса сервера; ничего не хранится.
 * Связи: сокет — DeviceChannelTransport; билет — DeviceChannelTicket; события принимает BackendMessagesService;
 * все изменения идут в [scope] (последовательной области), поэтому колбэки не обгоняют друг друга; аналог на iOS —
 * DeviceChannel.swift; проверяет DeviceChannelTest.
 */

package chat.inly.messenger.services.messages

import chat.inly.messenger.core.logging.AppLog
import chat.inly.messenger.models.messages.MessagesTuning
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Канал устройства.
 *
 * @property transport сокет.
 * @property ticket адрес и токен; `null` — сервер недоступен (повтор через паузу).
 * @property scope последовательная область: в ней идут все события.
 * @property delaysMillis паузы переподключения, мс (последняя повторяется).
 */
internal class DeviceChannel(
    private val transport: DeviceChannelTransport,
    private val ticket: suspend () -> DeviceChannelTicket?,
    private val scope: CoroutineScope,
    private val delaysMillis: List<Long> = MessagesTuning.RECONNECT_DELAYS_MILLIS,
) {
    /** Кадр сервера. */
    var onEvent: (DeviceChannelEvent) -> Unit = {}

    /** Канал открылся (после переподключения — забрать ленту). */
    var onOpen: () -> Unit = {}

    /** Канал открыт. */
    var isOpen: Boolean = false
        private set

    /** Канал нужен (приложение открыто). */
    private var wanted = false

    /** Номер попытки: выбирает паузу. */
    private var attempt = 0

    /** Номер подключения: события прежних сокетов отбрасываются. */
    private var generation = 0

    /** Отложенная попытка или получение билета. */
    private var retry: Job? = null

    /** Подключается; повтор, пока канал нужен, ничего не делает. */
    fun start() {
        scope.launch {
            if (wanted) return@launch
            wanted = true
            attempt = 0
            connect()
        }
    }

    /** Отключается (уход в фон). */
    fun stop() {
        scope.launch {
            wanted = false
            retry?.cancel()
            retry = null
            generation += 1
            transport.close()
            isOpen = false
        }
    }

    /** Кадр серверу — только когда канал открыт: «печатает…» не копится. */
    fun send(frame: String) {
        scope.launch { if (isOpen) transport.sendText(frame) }
    }

    /** Берёт билет и подключается; без билета — повтор через паузу. */
    private fun connect() {
        retry?.cancel()
        retry = scope.launch {
            // Адрес и токен этой попытки.
            val current = ticket()
            if (!wanted) return@launch
            if (current == null) {
                scheduleRetry()
                return@launch
            }
            generation += 1
            transport.connect(current.url, current.token, listener(generation))
        }
    }

    /** Слушатель сокета номера [number]: его события в [scope], запоздавшие отбрасываются. */
    private fun listener(number: Int): DeviceChannelTransport.Listener = object : DeviceChannelTransport.Listener {
        /** Сокет открыт. */
        override fun onOpen() {
            scope.launch {
                if (number != generation) return@launch
                isOpen = true
                attempt = 0
                this@DeviceChannel.onOpen.invoke()
            }
        }

        /** Кадр сервера. */
        override fun onText(text: String) {
            scope.launch {
                if (number != generation) return@launch
                DeviceChannelParser.parse(text)?.let(this@DeviceChannel.onEvent)
            }
        }

        /** Сокет закрыт. */
        override fun onClosed(code: Int) {
            scope.launch {
                if (number == generation) closed(code)
            }
        }
    }

    /** Закрылся: «сообщения выключены» — без повторов, остальное — переподключение. */
    private fun closed(code: Int) {
        isOpen = false
        if (!wanted) return
        if (code == CLOSE_MESSAGES_OFF) {
            AppLog.note("сообщения: канал закрыт — сообщения выключены на сервере")
            wanted = false
            return
        }
        scheduleRetry()
    }

    /** Следующая попытка через паузу. */
    private fun scheduleRetry() {
        // Пауза этой попытки.
        val pause = delaysMillis.getOrElse(attempt.coerceAtMost(delaysMillis.lastIndex)) { 0L }
        attempt += 1
        retry?.cancel()
        retry = scope.launch {
            if (pause > 0) delay(pause)
            if (wanted) connect()
        }
    }

    /** Значения канала. */
    private companion object {
        /** Код закрытия «сообщения выключены на сервере». */
        const val CLOSE_MESSAGES_OFF = 4503
    }
}
