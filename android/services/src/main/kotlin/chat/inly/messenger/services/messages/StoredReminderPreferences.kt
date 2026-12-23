/*
 * StoredReminderPreferences.kt
 * Inly Android · Services · Календарь
 *
 * Что делает: хранит выбор напоминаний и отметки о показе на устройстве.
 * Зачем: после перезапуска напоминание не должно потеряться или прийти второй раз.
 * Связи: StoredChatPreferences наблюдает тот же файл, в том числе при очистке данных.
 */

package chat.inly.messenger.services.messages

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import chat.inly.messenger.core.constants.StorageKeys
import chat.inly.messenger.core.logging.AppLog
import chat.inly.messenger.models.calendar.CalendarReminder
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import java.io.IOException

/**
 * Настройки напоминаний.
 *
 * @property store файл настроек устройства.
 * @property scope область приложения.
 * @property io диспетчер ввода-вывода.
 */
internal class StoredReminderPreferences(
    private val store: DataStore<Preferences>,
    private val scope: CoroutineScope,
    private val io: CoroutineDispatcher,
) : ReminderPreferences {
    /** Выбор и отметки о прошедших моментах пишутся вместе. */
    override fun setReminder(chatKey: String, eventId: String, reminder: CalendarReminder?, passed: Set<String>) {
        save { stored ->
            // Меняем последнюю версию внутри транзакции.
            val key = CalendarReminder.key(chatKey, eventId)
            stored.write(if (reminder == null) reminders(stored) - key else reminders(stored) + (key to reminder))
            stored.mark(passed)
        }
    }

    /** Повторные отметки порядок не меняют. */
    override fun markReminded(marks: Set<String>) {
        save { it.mark(marks) }
    }

    /** Чат очищен или группа покинута. */
    override fun forgetReminders(chatKey: String) {
        save { stored ->
            // Ключи и отметки начинаются одинаково.
            val prefix = CalendarReminder.prefix(chatKey)
            stored.write(reminders(stored).filterKeys { !it.startsWith(prefix) })
            stored[SHOWN] = Json.encodeToString(shown(stored).filterNot { it.startsWith(prefix) })
        }
    }

    /** Пишет выбор строками. */
    private fun MutablePreferences.write(reminders: Map<String, CalendarReminder>) {
        this[REMINDERS] = Json.encodeToString(reminders.mapValues { it.value.wire })
    }

    /** Добавляет отметки, самые старые вытесняются. */
    private fun MutablePreferences.mark(marks: Set<String>) {
        if (marks.isNotEmpty()) this[SHOWN] = Json.encodeToString((shown(this) + marks).distinct().takeLast(MAX_SHOWN))
    }

    /** Передаём изменение в очередь DataStore сразу, ввод-вывод остаётся на диспетчере хранилища. */
    private fun save(change: (MutablePreferences) -> Unit) {
        scope.launch(io, start = CoroutineStart.UNDISPATCHED) {
            try {
                store.edit { change(it) }
            } catch (error: IOException) {
                AppLog.note("напоминания: запись не удалась (${error.javaClass.simpleName})")
            }
        }
    }

    /** Чтение сохранённого. */
    companion object {
        /** Предел отметок о показе. */
        private const val MAX_SHOWN = 200

        /** Выбор напоминаний. */
        private val REMINDERS = stringPreferencesKey(StorageKeys.Messages.REMINDERS)

        /** Показанные напоминания. */
        private val SHOWN = stringPreferencesKey(StorageKeys.Messages.REMINDERS_SHOWN)

        /** Изменения других настроек не требуют повторного разбора. */
        fun snapshot(stored: Preferences): Pair<String?, String?> = stored[REMINDERS] to stored[SHOWN]

        /** Неизвестный вариант и повреждённая запись — не напоминать. */
        fun reminders(stored: Preferences): Map<String, CalendarReminder> = try {
            stored[REMINDERS]?.let { Json.decodeFromString<Map<String, String>>(it) }.orEmpty()
                .mapNotNull { (key, wire) -> CalendarReminder.of(wire)?.let { key to it } }.toMap()
        } catch (_: SerializationException) {
            emptyMap()
        }

        /** Отметки, старые первыми. */
        fun shown(stored: Preferences): List<String> = try {
            stored[SHOWN]?.let { Json.decodeFromString<List<String>>(it) }.orEmpty()
        } catch (_: SerializationException) {
            emptyList()
        }
    }
}
