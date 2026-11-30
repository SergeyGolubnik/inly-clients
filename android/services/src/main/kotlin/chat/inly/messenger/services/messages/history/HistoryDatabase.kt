/*
 * HistoryDatabase.kt
 * Inly Android · Services · Сообщения · Хранилище истории
 *
 * Что делает: описывает базу истории чатов: таблицы сообщений и служебных пометок, версия 1, экспорт схемы.
 * Зачем: история живёт в Room построчно и транзакционно (ADR-045); схема экспортируется в репозиторий, чтобы
 * следующая версия проверяла миграцию, а не угадывала её.
 * Связи: собирает MessagesGraph; открывает RoomHistoryStorage; таблицы — MessageRow и MetaRow, запросы — HistoryDao.
 */

package chat.inly.messenger.services.messages.history

import androidx.room.Database
import androidx.room.RoomDatabase

/** База истории чатов на телефоне. */
@Database(entities = [MessageRow::class, MetaRow::class], version = 1, exportSchema = true)
internal abstract class HistoryDatabase : RoomDatabase() {
    /** Запросы к истории. */
    abstract fun historyDao(): HistoryDao
}
