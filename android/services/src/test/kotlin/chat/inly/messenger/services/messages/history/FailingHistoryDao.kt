/*
 * FailingHistoryDao.kt
 * Inly Android · Services · Тесты · Хранилище истории
 *
 * Что делает: обёртка над настоящими запросами истории, которая роняет вставку сообщений — как обрыв посреди
 * транзакции переезда.
 * Зачем: проверить, что сбой переезда откатывает базу, не трогает прежний JSON и повторяется при следующем старте.
 * Связи: подставляется в RoomHistoryStorage в RoomHistoryStorageTest.
 */

package chat.inly.messenger.services.messages.history

import android.database.sqlite.SQLiteException

/**
 * Запросы истории со сбоем на вставке сообщений.
 *
 * @property delegate настоящие запросы, которые выполняются всегда, кроме вставки.
 */
internal class FailingHistoryDao(private val delegate: HistoryDao) : HistoryDao {
    /** Все сообщения — как у настоящих запросов. */
    override fun messages(): List<MessageRow> = delegate.messages()

    /** Пометка — как у настоящих запросов. */
    override fun meta(key: String): String? = delegate.meta(key)

    /** Пометка пишется как обычно: сбой только на сообщениях. */
    override fun putMeta(row: MetaRow) = delegate.putMeta(row)

    /** Вставка сообщений падает — так проверяется откат транзакции переезда. */
    override fun putMessages(rows: List<MessageRow>) {
        throw SQLiteException("переезд прерван")
    }

    /** Удаление чата — как у настоящих запросов. */
    override fun deleteChat(contactId: String) = delegate.deleteChat(contactId)

    /** Удаление пропавших строк — как у настоящих запросов. */
}
