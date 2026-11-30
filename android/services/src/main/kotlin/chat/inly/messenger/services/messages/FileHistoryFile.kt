/*
 * FileHistoryFile.kt
 * Inly Android · Services · Сообщения
 *
 * Что делает: читает прежний JSON-файл истории (до Room) и переименовывает его рядом — перенесённым или нечитаемым.
 * Зачем: переезд истории в Room идёт один раз и не должен терять данные: битый файл откладывается в сторону, а
 * перенесённый переименовывается, чтобы следующая запись его не затронула (копия живёт один релиз, ADR-045).
 * Связи: читает RoomHistoryStorage; создаёт MessagesGraph.
 */

package chat.inly.messenger.services.messages

import chat.inly.messenger.core.logging.AppLog
import java.io.File
import java.io.IOException

/**
 * Прежний файл истории на диске.
 *
 * @property file файл истории (папка создаётся при первой записи).
 * @property now часы для имени отложенной копии, секунды Unix.
 */
internal class FileHistoryFile(private val file: File, private val now: () -> Long) {
    /** Читает файл; ошибка ввода-вывода — как «нет файла» с записью в журнал. */
    fun read(): String? =
        try {
            if (file.exists()) file.readText() else null
        } catch (error: IOException) {
            AppLog.note("сообщения: файл истории не прочитался (${error.javaClass.simpleName})")
            null
        }

    /** Нечитаемый файл — рядом под именем `history-unreadable-<время>.json`. */
    fun setAside() {
        // Имя копии со временем отказа.
        val aside = File(file.parentFile, "history-unreadable-${now()}.json")
        if (file.renameTo(aside)) {
            AppLog.note("сообщения: нечитаемый файл истории сохранён рядом")
        } else {
            AppLog.note("сообщения: нечитаемый файл истории не отложен")
        }
    }

    /** Перенесённый в Room файл — рядом под именем `history-migrated-<at>.json`; [at] — время переезда. */
    fun markMigrated(at: Long) {
        // Имя копии, оставленной после переезда.
        val migrated = File(file.parentFile, "history-migrated-$at.json")
        if (file.renameTo(migrated)) {
            AppLog.note("сообщения: прежний файл истории перенесён в Room")
        } else {
            AppLog.note("сообщения: прежний файл истории не переименован")
        }
    }
}
