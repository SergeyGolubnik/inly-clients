/*
 * HistoryDao.kt
 * Inly Android · Services · Сообщения · Хранилище истории
 *
 * Что делает: описывает запросы к таблицам истории: все сообщения по порядку, служебные пометки, вставка строк
 * чата, удаление пропавших строк и целых чатов.
 * Зачем: запись идёт построчно и по изменившимся чатам (ADR-045), а не перезаписью всего файла; транзакцию
 * открывает RoomHistoryStorage, DAO только выполняет запросы.
 * Связи: читает и пишет RoomHistoryStorage; таблицы — MessageRow и MetaRow.
 */

package chat.inly.messenger.services.messages.history

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert

/** Запросы к базе истории. Вызовы блокируют поток: их делает RoomHistoryStorage на диспетчере ввода-вывода. */
@Dao
internal interface HistoryDao {
    /** Все сообщения истории: чат за чатом, внутри чата — старые первыми. */
    @Query("SELECT * FROM messages ORDER BY contact_id, created_at, id")
    fun messages(): List<MessageRow>

    /** Значение пометки [key]; `null` — пометки нет. */
    @Query("SELECT value FROM history_meta WHERE `key` = :key")
    fun meta(key: String): String?

    /** Пишет или заменяет пометку [row]. */
    @Upsert
    fun putMeta(row: MetaRow)

    /** Пишет или заменяет сообщения [rows]. */
    @Upsert
    fun putMessages(rows: List<MessageRow>)

    /** Удаляет чат [contactId] целиком. */
    @Query("DELETE FROM messages WHERE contact_id = :contactId")
    fun deleteChat(contactId: String)
}
