/*
 * StoredSimpleModePreferences.kt
 * Inly Android · Services · Простой режим
 *
 * Что делает: хранит вид списка и порядок избранных на устройстве.
 * Зачем: быстрые нажатия не должны терять предыдущий выбор или дублировать карточки.
 * Связи: StoredChatPreferences наблюдает тот же файл, в том числе при очистке данных.
 */

package chat.inly.messenger.services.messages

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import chat.inly.messenger.core.constants.StorageKeys
import chat.inly.messenger.core.logging.AppLog
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import java.io.IOException

/**
 * Настройки простого режима.
 *
 * @property store файл настроек устройства.
 * @property scope область приложения.
 * @property io диспетчер ввода-вывода.
 */
internal class StoredSimpleModePreferences(
    private val store: DataStore<Preferences>,
    private val scope: CoroutineScope,
    private val io: CoroutineDispatcher,
) : SimpleModePreferences {
    /** Выход из режима сохраняет выбор. */
    override fun setSimpleMode(enabled: Boolean) {
        save { it[ENABLED] = enabled }
    }

    /** Меняем последнюю версию внутри транзакции. */
    override fun setFavorite(contactId: String, favorite: Boolean) {
        save { stored ->
            // Повторное включение не переставляет выбранный чат в конец.
            val ids = favorites(stored)
            if (favorite != (contactId in ids)) {
                stored[FAVORITES] = Json.encodeToString(if (favorite) ids + contactId else ids - contactId)
            }
        }
    }

    /** Передаём изменение в очередь DataStore сразу, ввод-вывод остаётся на диспетчере хранилища. */
    private fun save(change: (MutablePreferences) -> Unit) {
        scope.launch(io, start = CoroutineStart.UNDISPATCHED) {
            try {
                store.edit { change(it) }
            } catch (error: IOException) {
                AppLog.note("избранное: запись не удалась (${error.javaClass.simpleName})")
            }
        }
    }

    /** Порядок задаётся выбором, а не датой последнего сообщения. */
    companion object {
        /** Переключатель режима. */
        val ENABLED = booleanPreferencesKey(StorageKeys.Messages.SIMPLE_MODE)

        /** Список ключей личных чатов и групп. */
        private val FAVORITES = stringPreferencesKey(StorageKeys.Messages.FAVORITES)

        /** Изменения других настроек не требуют повторного разбора списка. */
        fun snapshot(stored: Preferences): Pair<Boolean?, String?> = stored[ENABLED] to stored[FAVORITES]

        /** Повреждённая запись не должна приводить к выбору случайного адресата. */
        fun favorites(stored: Preferences): List<String> = try {
            stored[FAVORITES]?.let { Json.decodeFromString<List<String>>(it).distinct() }.orEmpty()
        } catch (_: SerializationException) {
            emptyList()
        }
    }
}
