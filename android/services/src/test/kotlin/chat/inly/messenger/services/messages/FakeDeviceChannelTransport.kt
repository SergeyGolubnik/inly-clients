/*
 * FakeDeviceChannelTransport.kt
 * Inly Android · Services · Тесты · Сообщения
 *
 * Что делает: сокет канала устройства для тестов: запоминает подключения и отправленные кадры, позволяет тесту
 * «открыть» сокет, прислать кадр и закрыть с кодом.
 * Зачем: проверять переподключение и разбор кадров без сети.
 * Связи: подменяет DeviceChannelTransport в тестах DeviceChannel и BackendMessagesService.
 */

package chat.inly.messenger.services.messages

/** Сокет канала для тестов. */
internal class FakeDeviceChannelTransport : DeviceChannelTransport {
    /** Адреса подключений по порядку. */
    val connects: MutableList<String> = mutableListOf()

    /** Токены подключений по порядку. */
    val tokens: MutableList<String> = mutableListOf()

    /** Кадры, отправленные приложением. */
    val sent: MutableList<String> = mutableListOf()

    /** Сколько раз сокет закрывали. */
    var closes: Int = 0
        private set

    /** Слушатель последнего подключения. */
    private var listener: DeviceChannelTransport.Listener? = null

    /** Подключение: запоминается, ничего не открывается само. */
    override fun connect(url: String, token: String, listener: DeviceChannelTransport.Listener) {
        connects.add(url)
        tokens.add(token)
        this.listener = listener
    }

    /** Отправка. */
    override fun sendText(text: String): Boolean {
        sent.add(text)
        return true
    }

    /** Закрытие. */
    override fun close() {
        closes += 1
        listener = null
    }

    /** Сервер открыл сокет. */
    fun open() {
        listener?.onOpen()
    }

    /** Сервер прислал кадр. */
    fun receive(text: String) {
        listener?.onText(text)
    }

    /** Сервер закрыл сокет с кодом [code]. */
    fun closeFromServer(code: Int) {
        listener?.onClosed(code)
    }
}
