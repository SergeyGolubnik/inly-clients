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
import androidx.datastore.preferences.core.Preferences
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
                }
        }
    }

    /** Меняет тему и пишет её на диск. */
    override fun setAppearance(value: AppAppearance) {
        if (_appearance.value == value) return
        _appearance.value = value
        AppLog.note("оформление: тема ${value.wire}")
        scope.launch(io) {
            try {
                store.edit { preferences -> preferences[APPEARANCE] = value.wire }
            } catch (error: IOException) {
                AppLog.note("оформление: запись не удалась (${error.javaClass.simpleName})")
            }
        }
    }

    /** Ключ записи. */
    private companion object {
        /** Тема оформления. */
        val APPEARANCE = stringPreferencesKey(StorageKeys.Settings.APPEARANCE)
    }
}
