/*
 * StoredCallJournal.kt
 * Inly Android · Services · Звонки
 *
 * Что делает: хранит журнал звонков в DataStore одной JSON-строкой; не больше [CallJournal.LIMIT] записей.
 * Зачем: те же настройки приложения, что у остальных сервисов; запись переживает перезапуск, а при удалении чата
 * звонки контакта стираются вместе с перепиской.
 * Связи: реализует CallJournal; ключ — StorageKeys.Calls.JOURNAL; создаёт CallGraph.
 */

package chat.inly.messenger.services.call

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import chat.inly.messenger.core.constants.StorageKeys
import chat.inly.messenger.core.logging.AppLog
import chat.inly.messenger.models.call.CallJournalEntry
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.updateAndGet
import kotlinx.coroutines.launch
import kotlinx.serialization.SerializationException
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.io.IOException

/**
 * Журнал звонков в DataStore.
 *
 * @property store хранилище настроек.
 * @property scope область приложения.
 * @property io диспетчер ввода-вывода.
 */
internal class StoredCallJournal(
    private val store: DataStore<Preferences>,
    private val scope: CoroutineScope,
    private val io: CoroutineDispatcher,
) : CallJournal {
    /** Записи журнала. */
    private val _entries = MutableStateFlow<List<CallJournalEntry>>(emptyList())

    /** Записи только для чтения. */
    override val entries: StateFlow<List<CallJournalEntry>> = _entries.asStateFlow()

    init {
        // Чтение с диска один раз; записи, сделанные до чтения, не теряются.
        scope.launch(io) {
            // Записи настроек или пустые при ошибке диска.
            val stored = store.data.catch { error ->
                if (error !is IOException) throw error
                emit(emptyPreferences())
            }.first()
            // Записи с диска; повреждённая строка — пустой журнал.
            val loaded = stored[JOURNAL]?.let(::decode).orEmpty()
            _entries.update { current -> merge(loaded, current) }
        }
    }

    /** Добавляет запись, если звонка с таким id ещё нет. */
    override fun record(entry: CallJournalEntry) {
        // Журнал после добавления.
        val updated = _entries.updateAndGet { current ->
            if (current.any { it.id == entry.id }) current else merge(current, listOf(entry))
        }
        persist(updated)
    }

    /** Убирает звонки контакта. */
    override fun forget(contactId: String) {
        persist(_entries.updateAndGet { current -> current.filterNot { it.contactId == contactId } })
    }

    /** Записи [first] и [second] без повторов по id, по времени конца, не больше предела. */
    private fun merge(first: List<CallJournalEntry>, second: List<CallJournalEntry>): List<CallJournalEntry> =
        (first + second).distinctBy { it.id }.sortedBy { it.endedAt }.takeLast(CallJournal.LIMIT)

    /** Разбор строки с диска; повреждённая — пустой список. */
    private fun decode(json: String): List<CallJournalEntry> =
        try {
            Json.decodeFromString(ListSerializer(CallJournalDto.serializer()), json).map(CallJournalDto::toEntry)
        } catch (_: SerializationException) {
            AppLog.note("звонки: журнал не прочитан")
            emptyList()
        }

    /** Пишет журнал на диск в фоне. */
    private fun persist(entries: List<CallJournalEntry>) {
        scope.launch(io) {
            try {
                store.edit { preferences ->
                    preferences[JOURNAL] = Json.encodeToString(
                        ListSerializer(CallJournalDto.serializer()),
                        entries.map(CallJournalDto::of),
                    )
                }
            } catch (error: IOException) {
                AppLog.note("звонки: журнал не записан (${error.javaClass.simpleName})")
            }
        }
    }

    /** Ключ записи. */
    private companion object {
        /** Журнал JSON. */
        val JOURNAL = stringPreferencesKey(StorageKeys.Calls.JOURNAL)
    }
}
