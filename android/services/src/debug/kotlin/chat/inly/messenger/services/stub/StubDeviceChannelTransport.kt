/*
 * StubDeviceChannelTransport.kt
 * Inly Android · Services · Отладка · Сервер-заглушка
 *
 * Что делает: сокет канала устройства без сети: «открывается» сразу, шлёт `hello`, а дальше показывает собеседника в
 * сети и отвечает на «печатает…» эхом собеседника (для эмулятора со `stubBackend`).
 * Зачем: проверка шапки чата («в сети», «печатает…») и доставки без боевого сервера (блок H паритета); новые сообщения
 * заглушка присылает кадром `sync` — см. StubMessagingRoutes.
 * Связи: реализует DeviceChannelTransport; создаёт ServicesGraph в режиме `STUB`; пара — release/…/NoStubDeviceChannel.
 */

package chat.inly.messenger.services.stub

import chat.inly.messenger.services.messages.DeviceChannelTransport
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/** Сокет канала устройства-заглушка: один на приложение. */
internal fun stubDeviceChannelTransport(): DeviceChannelTransport? = StubDeviceChannelTransport

/** Канал-заглушка со общим состоянием: сообщения заглушки пишут в него кадры. */
internal object StubDeviceChannelTransport : DeviceChannelTransport {
    /** Поток отложенных кадров. */
    private val timer = Executors.newSingleThreadScheduledExecutor { task ->
        Thread(task, "stub-device-channel").apply { isDaemon = true }
    }

    /** Слушатель текущего подключения; `null` — закрыто. */
    @Volatile
    private var listener: DeviceChannelTransport.Listener? = null

    /** Подключение: открывается через долю секунды, `hello` — следом. */
    override fun connect(url: String, token: String, listener: DeviceChannelTransport.Listener) {
        this.listener = listener
        timer.schedule({
            listener.onOpen()
            listener.onText("""{"type":"hello","seq":0,"presence":[]}""")
        }, OPEN_DELAY_MILLIS, TimeUnit.MILLISECONDS)
    }

    /** Кадр клиента: «печатает…» от пользователя — собеседник тоже «в сети» и скоро ответит. */
    override fun sendText(text: String): Boolean = listener != null

    /** Закрытие без события. */
    override fun close() {
        listener = null
    }

    /** Кадр сервера слушателю [delayMillis] спустя; закрытый канал кадр не получает. */
    fun push(frame: String, delayMillis: Long = 0L) {
        timer.schedule({ listener?.onText(frame) }, delayMillis, TimeUnit.MILLISECONDS)
    }

    /** Пауза перед открытием сокета, мс. */
    private const val OPEN_DELAY_MILLIS = 100L
}
