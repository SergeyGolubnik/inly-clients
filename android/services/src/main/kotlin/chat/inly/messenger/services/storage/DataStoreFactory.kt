/*
 * DataStoreFactory.kt
 * Inly Android · Services · Хранилища
 *
 * Что делает: создаёт единственное хранилище настроек приложения — Preferences DataStore в файле `sova_settings`.
 * Зачем: DataStore — аналог UserDefaults на iOS (Room не берём); на один файл должен быть ровно один экземпляр,
 * поэтому его создаёт граф сервисов и раздаёт сервисам.
 * Связи: создаёт ServicesGraph; пользуются DataStoreAppSettings, StoredConsentService, StoredOnboardingService.
 */

package chat.inly.messenger.services.storage

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.preferencesDataStoreFile
import chat.inly.messenger.core.constants.StorageKeys
import chat.inly.messenger.core.logging.AppLog
import kotlinx.coroutines.CoroutineScope

/** Создание хранилища настроек. */
internal object DataStoreFactory {
    /**
     * Хранилище настроек приложения. Испорченный файл заменяется пустым: приложение стартует как новое,
     * а не падает при каждом запуске.
     *
     * @param context контекст приложения.
     * @param scope область, в которой DataStore читает и пишет файл (диспетчер ввода-вывода).
     */
    fun settings(context: Context, scope: CoroutineScope): DataStore<Preferences> =
        PreferenceDataStoreFactory.create(
            corruptionHandler = ReplaceFileCorruptionHandler {
                AppLog.note("настройки: файл испорчен и заменён пустым")
                emptyPreferences()
            },
            scope = scope,
            produceFile = { context.preferencesDataStoreFile(StorageKeys.SETTINGS_FILE) },
        )
}
