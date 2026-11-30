/*
 * RoomHistoryStorage.kt
 * Inly Android · Services · Сообщения · Хранилище истории
 *
 * Что делает: хранит историю чатов в Room (ADR-045): при первом открытии переносит прежний JSON в базу одной
 * транзакцией, читает снимок по чатам и сохраняет только изменившиеся чаты одной транзакцией.
 * Зачем: запись файла целиком становится всё дороже с ростом истории, а один битый JSON откладывал всю историю;
 * построчное хранение пишет только изменённое, а переезд не теряет ни одного сообщения и повторяется после обрыва.
 * Связи: реализует HistoryStorage; пользуется MessagesStore; читает HistoryDao и прежний FileHistoryFile;
 * собирает MessagesGraph.
 */

package chat.inly.messenger.services.messages.history

import android.database.SQLException
import chat.inly.messenger.core.logging.AppLog
import chat.inly.messenger.services.backend.dto.BackendJson
import chat.inly.messenger.services.messages.FileHistoryFile
import chat.inly.messenger.services.messages.HistoryStorage
import chat.inly.messenger.services.messages.MessagesArchive
import chat.inly.messenger.services.messages.StoredMessage
import kotlinx.serialization.SerializationException

/**
 * История чатов в Room с переездом из прежнего JSON.
 *
 * @property database открытая база истории.
 * @property legacy прежний файл истории: читается один раз, при переезде переименовывается.
 * @property now часы для имени переименованного файла, секунды Unix.
 * @property dao запросы к базе; подменяется в тестах, чтобы проверить обрыв посреди переезда.
 */
internal class RoomHistoryStorage(
    private val database: HistoryDatabase,
    private val legacy: FileHistoryFile,
    private val now: () -> Long,
    private val dao: (HistoryDatabase) -> HistoryDao = { it.historyDao() },
) : HistoryStorage {
    /** Снимок, сохранённый последним: с ним по значению сравниваются чаты при записи. */
    private var saved: MessagesArchive? = null

    /** Переезд и снимок из базы; `null` — переезд не прошёл, JSON остался на месте и будет повторён. */
    override fun load(): MessagesArchive? {
        if (!migrate()) return null
        // Снимок истории из базы: он же — база сравнения для записи.
        val archive = snapshot()
        saved = archive
        return archive
    }

    /**
     * Сохраняет [archive] одной транзакцией: пишутся только чаты с другим списком (сравнение по значению), из чата
     * уходят пропавшие строки, пропавшие чаты удаляются целиком, курсор пишется всегда. Сбой базы не роняет
     * приложение: история остаётся прежней, а следующая запись повторит эти чаты.
     */
    override fun save(archive: MessagesArchive) {
        // Прежний снимок: `null` — сохранений ещё не было.
        val previous = saved
        try {
            database.runInTransaction {
                for ((contactId, list) in archive.chats) {
                    // Список равен прошлому снимку по значению — чат не менялся (снимок каждый раз собирается заново).
                    if (previous?.chats?.get(contactId) == list) continue
                    write(contactId, list)
                }
                // Чаты, которых в новом снимке не осталось.
                val gone = previous?.chats?.keys.orEmpty() - archive.chats.keys
                for (contactId in gone) dao(database).deleteChat(contactId)
                dao(database).putMeta(MetaRow(KEY_CURSOR, archive.cursor.toString()))
            }
        } catch (error: SQLException) {
            AppLog.note("сообщения: история не записалась (${error.javaClass.simpleName})")
            return
        }
        saved = archive
    }

    /** Переезд прежнего JSON в базу; `false` — транзакция не прошла, JSON не тронут. */
    private fun migrate(): Boolean {
        // Флаг переезда: стоит — прежний файл больше не читается.
        if (dao(database).meta(KEY_JSON_IMPORTED) != null) return true
        // Содержимое прежнего файла; `null` — файла нет.
        val text = legacy.read()
        // Прежняя история; `null` — файла нет или он битый.
        val archive = text?.let { parse(it) }
        // Итог переноса: переносить нечего — `true`, иначе итог транзакции.
        val imported = archive?.let { import(it) } ?: true
        if (!imported) return false
        if (archive != null) {
            // Перенесённый файл остаётся рядом копией на один релиз.
            legacy.markMigrated(now())
        } else {
            // Битый файл не затирается, а откладывается рядом; флаг ставится и без файла.
            if (text != null) legacy.setAside()
            markImported()
        }
        return true
    }

    /** Прежняя история из текста [text]; `null` — файл не разобрался. */
    private fun parse(text: String): MessagesArchive? =
        try {
            BackendJson.format.decodeFromString(MessagesArchive.serializer(), text)
        } catch (_: SerializationException) {
            AppLog.note("сообщения: файл истории не прочитался")
            null
        }

    /** Переносит [archive] в базу одной транзакцией: сообщения, курсор и флаг переезда вместе. */
    private fun import(archive: MessagesArchive): Boolean =
        try {
            database.runInTransaction {
                // Все сообщения прежней истории.
                val rows = archive.chats.values.flatten().map { MessageRow.of(it) }
                if (rows.isNotEmpty()) dao(database).putMessages(rows)
                dao(database).putMeta(MetaRow(KEY_CURSOR, archive.cursor.toString()))
                dao(database).putMeta(MetaRow(KEY_JSON_IMPORTED, FLAG_IMPORTED))
            }
            true
        } catch (error: SQLException) {
            AppLog.note("сообщения: переезд истории в Room не прошёл (${error.javaClass.simpleName})")
            false
        }

    /** Ставит флаг переезда: без файла и после битого файла переносить больше нечего. */
    private fun markImported() {
        database.runInTransaction { dao(database).putMeta(MetaRow(KEY_JSON_IMPORTED, FLAG_IMPORTED)) }
    }

    /** Снимок истории из базы: курсор и сообщения каждого чата старыми первыми. */
    private fun snapshot(): MessagesArchive {
        // Запросы базы: пометки и сообщения.
        val queries = dao(database)
        // Курсор ленты; `0` — истории ещё не было.
        val cursor = queries.meta(KEY_CURSOR)?.toLongOrNull() ?: 0L
        // Сообщения всех чатов: запрос уже упорядочен по `created_at`.
        val rows = queries.messages()
        // Сообщения по чатам в порядке запроса.
        val chats = rows.groupBy { it.contactId }.mapValues { (_, list) -> list.map { it.toStored() } }
        return MessagesArchive(cursor, chats)
    }

    /** Пишет чат [contactId] заново: удалить и вставить (без списка id — лимит 999 переменных SQLite на API 29). */
    private fun write(contactId: String, list: List<StoredMessage>) {
        dao(database).deleteChat(contactId)
        if (list.isNotEmpty()) dao(database).putMessages(list.map { MessageRow.of(it) })
    }

    /** Ключи и значения таблицы пометок. */
    private companion object {
        /** Пометка «прежний JSON уже перенесён». */
        const val KEY_JSON_IMPORTED = "json_imported"

        /** Пометка «курсор ленты сервера». */
        const val KEY_CURSOR = "cursor"

        /** Значение пометки переезда. */
        const val FLAG_IMPORTED = "1"
    }
}
