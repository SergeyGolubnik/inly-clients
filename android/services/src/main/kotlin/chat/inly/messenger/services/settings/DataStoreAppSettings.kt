/*
 * DataStoreAppSettings.kt
 * Inly Android · Services · Настройки
 *
 * Что делает: хранит настройки приложения в Preferences DataStore и отдаёт их потоками.
 * Зачем: настройка переживает перезапуск; чтение не блокирует главный поток, а ошибка диска даёт значение по
 * умолчанию, а не падение.
 * Связи: реализует AppSettings; хранилище — DataStoreFactory; ключи — StorageKeys.Settings.
 */

package chat.inly.messenger.services.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import chat.inly.messenger.core.constants.StorageKeys
import chat.inly.messenger.core.logging.AppLog
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOf
import java.io.IOException

/**
 * Настройки в DataStore.
 *
 * @property store хранилище настроек приложения.
 * @property defaultBackendUrl адрес сервера, когда разработчик не задал свой: текущий адрес из подписанного конфига
 * (ServerDirectory, C-0010).
 */
internal class DataStoreAppSettings(
    private val store: DataStore<Preferences>,
    private val defaultBackendUrl: Flow<String>,
) : AppSettings {
    /** Настройки с постоянным адресом по умолчанию (тесты). */
    constructor(store: DataStore<Preferences>, defaultBackendUrl: String) : this(store, flowOf(defaultBackendUrl))

    /** Адрес сервера: сохранённый разработчиком или текущий из конфига; ошибка чтения — адрес по умолчанию. */
    override val backendUrl: Flow<String> = store.data
        .catch { error ->
            if (error !is IOException) throw error
            AppLog.note("настройки: чтение не удалось, берутся значения по умолчанию")
            emit(emptyPreferences())
        }
        .combine(defaultBackendUrl) { preferences, fallback ->
            preferences[BACKEND_URL]?.takeIf { it.isNotBlank() } ?: fallback
        }
        .distinctUntilChanged()

    /** Записывает адрес сервера; пустое значение стирает запись. */
    override suspend fun setBackendUrl(value: String?) {
        // Адрес без пробелов по краям; пустой — «вернуть по умолчанию».
        val trimmed = value?.trim().orEmpty()
        try {
            store.edit { preferences ->
                if (trimmed.isEmpty()) preferences.remove(BACKEND_URL) else preferences[BACKEND_URL] = trimmed
            }
        } catch (error: IOException) {
            AppLog.note("настройки: запись не удалась (${error.javaClass.simpleName})")
        }
    }

    /** Ключи записей. */
    private companion object {
        /** Адрес сервера, заданный разработчиком. */
        val BACKEND_URL = stringPreferencesKey(StorageKeys.Settings.BACKEND_URL)
    }
}
