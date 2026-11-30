/*
 * DataStoreConfigCache.kt
 * Inly Android · Services · Конфиг сервера
 *
 * Что делает: хранит текст последнего валидного ответа `GET /v1/config` в настройках DataStore.
 * Зачем: после перезапуска без сети приложение идёт на адреса из последнего конфига; подпись проверяется заново при
 * чтении, поэтому подмена файла ничего не даёт (C-0010).
 * Связи: реализует ConfigCache для ServerDirectory; ключ — StorageKeys.Settings.CLIENT_CONFIG.
 */

package chat.inly.messenger.services.config

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import chat.inly.messenger.core.constants.StorageKeys
import chat.inly.messenger.core.logging.AppLog
import kotlinx.coroutines.flow.first
import java.io.IOException

/**
 * Кэш конфига в DataStore.
 *
 * @property store хранилище настроек приложения.
 */
internal class DataStoreConfigCache(private val store: DataStore<Preferences>) : ConfigCache {
    /** Сохранённый текст; ошибка диска — `null`. */
    override suspend fun read(): String? =
        try {
            store.data.first()[KEY]
        } catch (_: IOException) {
            null
        }

    /** Сохраняет текст; ошибка диска — запись в журнал. */
    override suspend fun write(body: String) {
        try {
            store.edit { it[KEY] = body }
        } catch (error: IOException) {
            AppLog.note("конфиг сервера: запись не удалась (${error.javaClass.simpleName})")
        }
    }

    /** Ключ записи. */
    private companion object {
        /** Текст ответа `/v1/config`. */
        val KEY = stringPreferencesKey(StorageKeys.Settings.CLIENT_CONFIG)
    }
}
