/*
 * RecordingHistoryDao.kt
 * Inly Android · Services · Тесты · Хранилище истории
 *
 * Что делает: обёртка над настоящими запросами истории, которая считает вставки сообщений и удаления.
 * Зачем: проверить, что при сохранении пишутся только изменившиеся чаты, а курсор пишется всегда.
 * Связи: подставляется в RoomHistoryStorage в RoomHistoryStorageTest.
 */

package chat.inly.messenger.services.messages.history

/**
 * Запросы истории со счётчиками.
 *
 * @property delegate настоящие запросы, которые выполняются как есть.
 */
internal class RecordingHistoryDao(private val delegate: HistoryDao) : HistoryDao {
    /** Сколько раз вставляли сообщения. */
    var inserts: Int = 0
        private set

    /** Сколько раз удаляли чат целиком. */
    var chatDeletes: Int = 0
        private set

    /** Все сообщения — как у настоящих запросов. */
    override fun messages(): List<MessageRow> = delegate.messages()

    /** Пометка — как у настоящих запросов. */
    override fun meta(key: String): String? = delegate.meta(key)

    /** Пометка пишется как обычно. */
    override fun putMeta(row: MetaRow) = delegate.putMeta(row)

    /** Вставка сообщений считается. */
    override fun putMessages(rows: List<MessageRow>) {
        inserts += 1
        delegate.putMessages(rows)
    }

    /** Удаление чата считается. */
    override fun deleteChat(contactId: String) {
        chatDeletes += 1
        delegate.deleteChat(contactId)
    }

    /** Удаление пропавших строк — как у настоящих запросов. */
}
