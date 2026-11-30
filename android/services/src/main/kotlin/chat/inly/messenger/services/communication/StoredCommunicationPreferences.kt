/*
 * StoredCommunicationPreferences.kt
 * Inly Android · Services · Общение · Хранилище
 *
 * Что делает: хранит локальные данные «Общения» в DataStore настроек: читает один раз при старте, дальше источник
 * правды — поток; запись идёт в фоне.
 * Зачем: имя, метки и свой язык приглашений остаются на телефоне и не уходят на сервер (кроме имени в приглашении,
 * которое человек сам разрешил).
 * Связи: реализует CommunicationPreferences; ключи — StorageKeys.Communication (значения не менять).
 */

package chat.inly.messenger.services.communication

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import chat.inly.messenger.core.constants.StorageKeys
import chat.inly.messenger.core.logging.AppLog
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
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import java.io.IOException

/**
 * Локальные данные «Общения» в DataStore.
 *
 * @property store хранилище настроек.
 * @property scope область приложения.
 * @property io диспетчер ввода-вывода.
 */
internal class StoredCommunicationPreferences(
    private val store: DataStore<Preferences>,
    private val scope: CoroutineScope,
    private val io: CoroutineDispatcher,
) : CommunicationPreferences {
    /** Текущие данные. */
    private val _prefs = MutableStateFlow(CommunicationPrefs())

    /** Текущие данные только для чтения. */
    override val prefs: StateFlow<CommunicationPrefs> = _prefs.asStateFlow()

    init {
        // Чтение с диска — один раз при старте; до него поток отдаёт пустые данные с isLoaded = false.
        scope.launch(io) {
            // Записи настроек или пустые при ошибке диска.
            val stored = store.data.catch { error ->
                if (error !is IOException) throw error
                emit(emptyPreferences())
            }.first()
            _prefs.update { current ->
                current.copy(
                    isLoaded = true,
                    displayName = stored[DISPLAY_NAME].orEmpty(),
                    showName = stored[SHOW_NAME] ?: true,
                    myLanguage = stored[MY_LANGUAGE],
                    labels = stored[LABELS]?.let(::decodeLabels).orEmpty(),
                )
            }
        }
    }

    /** Имена из телефонной книги: только в памяти. */
    override fun setPhoneNames(names: Map<String, String>) {
        _prefs.update { it.copy(phoneNames = names) }
    }

    /** Имя: чистится, запоминается, пишется на диск. */
    override fun setDisplayName(name: String) {
        // Имя в одну строку, без лишних пробелов.
        val clean = clean(name)
        _prefs.update { it.copy(displayName = clean) }
        persist { preferences -> preferences[DISPLAY_NAME] = clean }
    }

    /** «Показывать моё имя». */
    override fun setShowName(show: Boolean) {
        _prefs.update { it.copy(showName = show) }
        persist { preferences -> preferences[SHOW_NAME] = show }
    }

    /** Свой язык: запоминается и пишется на диск. */
    override fun setMyLanguage(code: String) {
        _prefs.update { it.copy(myLanguage = code) }
        persist { preferences -> preferences[MY_LANGUAGE] = code }
    }

    /** Метка контакта: пустая убирает запись. */
    override fun setLabel(contactId: String, label: String) {
        // Метка в одну строку; пустая — убрать.
        val clean = clean(label)
        // Метки после изменения.
        val labels = _prefs.updateAndGet { current ->
            // Метки после правки: пустая метка убирает запись.
            val changed = if (clean.isEmpty()) current.labels - contactId else current.labels + (contactId to clean)
            current.copy(labels = changed)
        }.labels
        persist { preferences -> preferences[LABELS] = Json.encodeToString(LABELS_SERIALIZER, labels) }
    }

    /** Имя в одну строку: пробелы сжаты, длина ограничена. */
    private fun clean(value: String): String =
        value.split(Regex("\\s+"))
            .filter(String::isNotEmpty)
            .joinToString(" ")
            .take(CommunicationPreferences.MAX_NAME_LENGTH)

    /** Метки из JSON; повреждённая запись — пустые метки. */
    private fun decodeLabels(json: String): Map<String, String> =
        try {
            Json.decodeFromString(LABELS_SERIALIZER, json)
        } catch (_: SerializationException) {
            AppLog.note("общение: метки контактов не прочитаны")
            emptyMap()
        }

    /** Пишет изменение [edit] на диск в фоне. */
    private fun persist(edit: (MutablePreferences) -> Unit) {
        scope.launch(io) {
            try {
                store.edit { preferences -> edit(preferences) }
            } catch (error: IOException) {
                AppLog.note("общение: запись не удалась (${error.javaClass.simpleName})")
            }
        }
    }

    /** Ключи записей. */
    private companion object {
        /** Имя. */
        val DISPLAY_NAME = stringPreferencesKey(StorageKeys.Communication.DISPLAY_NAME)

        /** «Показывать моё имя». */
        val SHOW_NAME = booleanPreferencesKey(StorageKeys.Communication.SHOW_NAME)

        /** Свой язык. */
        val MY_LANGUAGE = stringPreferencesKey(StorageKeys.Communication.MY_LANGUAGE)

        /** Метки контактов JSON. */
        val LABELS = stringPreferencesKey(StorageKeys.Communication.CONTACT_LABELS)

        /** Сериализатор меток. */
        val LABELS_SERIALIZER = MapSerializer(String.serializer(), String.serializer())
    }
}
