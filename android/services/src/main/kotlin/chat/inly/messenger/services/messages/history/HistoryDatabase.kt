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

import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.RoomDatabase

/** База истории чатов на телефоне. */
// Версия 2 (C-0051): поля сообщений групп — sender_member_id, sender_name, member_reactions
// (новые колонки, без потерь). Версия 3 (C-0052): колонка mentions — упоминания группы.
// Версия 4 (C-0053): колонка link_preview — превью ссылки. Версия 5 (C-0054): att_video_note — видеокружок.
// Версия 6 (C-0068): disappear_s, expires_at, disappear_set — исчезающие сообщения и строка таймера.
// Версия 9 (C-0072): sticker — стикер `{p, i, e}`.
// Версия 11 (C-0113): arrival — фраза о прибытии, по умолчанию false для прежних строк.
// Версия 12 (C-0115): cal — тихое изменение календаря группы.
// Версия 13 (C-0121, C-0118): arrival_mark и location — карточка отметки и геопозиция, JSON.
// Версия 14 (C-0116): alb — тихое изменение альбома группы.
// Версия 15 (C-0117): sos — SOS и отбой, JSON.
// Версия 16 (C-0126): att_sticker — эмодзи своего стикера у вложения-картинки.
@Database(
    entities = [MessageRow::class, MetaRow::class],
    version = 16,
    exportSchema = true,
    autoMigrations = [
        AutoMigration(from = 1, to = 2),
        AutoMigration(from = 2, to = 3),
        AutoMigration(from = 3, to = 4),
        AutoMigration(from = 4, to = 5),
        AutoMigration(from = 5, to = 6),
        AutoMigration(from = 6, to = 7),
        AutoMigration(from = 7, to = 8),
        AutoMigration(from = 8, to = 9),
        AutoMigration(from = 9, to = 10),
        AutoMigration(from = 10, to = 11),
        AutoMigration(from = 11, to = 12),
        AutoMigration(from = 12, to = 13),
        AutoMigration(from = 13, to = 14),
        AutoMigration(from = 14, to = 15),
        AutoMigration(from = 15, to = 16),
    ],
)
internal abstract class HistoryDatabase : RoomDatabase() {
    /** Запросы к истории. */
    abstract fun historyDao(): HistoryDao
}
