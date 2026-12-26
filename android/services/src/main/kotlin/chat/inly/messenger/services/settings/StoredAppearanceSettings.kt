/*
 * StoredAppearanceSettings.kt
 * Inly Android · Services · Настройки
 *
 * Что делает: хранит тему оформления в DataStore под ключом iOS (`ui.appearance`) и отдаёт её потоком.
 * Зачем: выбор переживает перезапуск; запись идёт в фоне, а поток сразу показывает новое значение — корень
 * приложения перекрашивается без перезапуска.
 * Связи: реализует AppearanceSettings; хранилище — DataStoreFactory; ключ — StorageKeys.Settings; значения —
 * AppAppearance.wire.
 */

package chat.inly.messenger.services.settings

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
import kotlinx.coroutines.launch
import java.io.IOException

/**
 * Тема оформления в DataStore.
 *
 * @property store хранилище настроек приложения.
 * @property scope область записи.
 * @property io диспетчер диска.
 */
internal class StoredAppearanceSettings(
    private val store: DataStore<Preferences>,
    private val scope: CoroutineScope,
    private val io: CoroutineDispatcher,
) : AppearanceSettings {
    /** Текущая тема. */
    private val _appearance = MutableStateFlow(AppAppearance.SYSTEM)

    /** Текущая тема только для чтения. */
    override val appearance: StateFlow<AppAppearance> = _appearance.asStateFlow()

    /** Текущий режим чтения. */
    private val _reading = MutableStateFlow(ReadingSettings())

    /** Режим чтения только для чтения. */
    override val reading: StateFlow<ReadingSettings> = _reading.asStateFlow()

    init {
        // Чтение с диска — один раз; дальше источник правды — поток.
        scope.launch(io) {
            store.data
                .catch { error ->
                    if (error !is IOException) throw error
                    emit(emptyPreferences())
                }
                .collect { preferences ->
                    _appearance.value = AppAppearance.fromWire(preferences[APPEARANCE])
                    _reading.value = ReadingSettings(
                        textSize = ReadingTextSize.fromWire(preferences[READING_SIZE]),
                        highContrast = preferences[READING_CONTRAST] == true,
                        boldText = preferences[READING_BOLD] == true,
                    )
                }
        }
    }

    /** Меняет тему и пишет её на диск. */
    override fun setAppearance(value: AppAppearance) {
        if (_appearance.value == value) return
        _appearance.value = value
        AppLog.note("оформление: тема ${value.wire}")
        write { it[APPEARANCE] = value.wire }
    }

    /** Меняет режим чтения и пишет его на диск. */
    override fun setReading(value: ReadingSettings) {
        if (_reading.value == value) return
        _reading.value = value
        AppLog.note("оформление: режим чтения, текст ${value.textSize.wire}")
        write {
            it[READING_SIZE] = value.textSize.wire
            it[READING_CONTRAST] = value.highContrast
            it[READING_BOLD] = value.boldText
        }
    }

    /** Запись в фоне; отказ диска не мешает работе. */
    private fun write(change: (MutablePreferences) -> Unit) {
        scope.launch(io) {
            try {
                store.edit { preferences -> change(preferences) }
            } catch (error: IOException) {
                AppLog.note("оформление: запись не удалась (${error.javaClass.simpleName})")
            }
        }
    }

    /** Ключ записи. */
    private companion object {
        /** Тема оформления. */
        val APPEARANCE = stringPreferencesKey(StorageKeys.Settings.APPEARANCE)

        /** Режим чтения. */
        val READING_SIZE = stringPreferencesKey(StorageKeys.Settings.READING_SIZE)
        val READING_CONTRAST = booleanPreferencesKey(StorageKeys.Settings.READING_CONTRAST)
        val READING_BOLD = booleanPreferencesKey(StorageKeys.Settings.READING_BOLD)
    }
}
