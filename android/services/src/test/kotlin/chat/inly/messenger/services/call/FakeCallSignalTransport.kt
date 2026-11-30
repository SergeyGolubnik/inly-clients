/*
 * FakeCallSignalTransport.kt
 * Inly Android · Services · Тесты · Звонки
 *
 * Что делает: заменяет сокет звонка в тестах: запоминает адрес и токен подключений, записывает отправленные команды и
 * даёт тесту «прислать» сигналы и закрытие от имени сервера.
 * Зачем: переподключения и порядок команд проверяются без сети.
 * Связи: подменяет CallSignalTransport; используют CallSignalClientTest и LiveCallEngineTest.
 */

package chat.inly.messenger.services.call

/** Сокет звонка в памяти. */
internal class FakeCallSignalTransport : CallSignalTransport {
    /** Слушатель последнего подключения. */
    var listener: CallSignalTransport.Listener? = null
        private set

    /** Адреса подключений по порядку. */
    val urls = mutableListOf<String>()

    /** Токены подключений по порядку. */
    val tokens = mutableListOf<String>()

    /** Текстовые кадры, ушедшие в сокет. */
    val texts = mutableListOf<String>()

    /** Сокет закрыт приложением. */
    var closed: Boolean = false
        private set

    /** Сокет принимает отправку. */
    var accepts: Boolean = true

    /** Запоминает подключение. */
    override fun connect(url: String, token: String, listener: CallSignalTransport.Listener) {
        urls += url
        tokens += token
        this.listener = listener
        closed = false
    }

    /** Записывает текстовый кадр. */
    override fun sendText(text: String): Boolean {
        if (accepts) texts += text
        return accepts
    }

    /** Закрывает сокет. */
    override fun close() {
        closed = true
    }

    /** Сервер открыл сокет. */
    fun serverOpens() {
        listener?.onOpen()
    }

    /** Сервер прислал текстовый кадр. */
    fun serverSends(text: String) {
        listener?.onText(text)
    }

    /** Сокет закрылся с [code]. */
    fun serverCloses(code: Int, reason: String = "") {
        listener?.onClosed(code, reason)
    }
}
