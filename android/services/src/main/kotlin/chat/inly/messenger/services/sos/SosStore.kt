/*
 * SosStore.kt
 * Inly Android · Services · SOS
 *
 * Что делает: хранит на устройстве выбор близких, настройку точки и последний SOS.
 * Зачем: после перезапуска экран показывает доставку, а отбой доходит до всех. Список близких на сервер не уходит.
 * Связи: пишет SosController; файл настроек общий, при удалении данных он стирается целиком.
 */

package chat.inly.messenger.services.sos

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import chat.inly.messenger.core.constants.StorageKeys
import chat.inly.messenger.core.logging.AppLog
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import java.io.IOException

/**
 * Сохранённое.
 *
 * @property people выбранные контакты в порядке выбора.
 * @property place прикладывать точку.
 * @property alert последний SOS.
 * @property hidden кнопка SOS убрана из «Чатов».
 * @property live вместо одной точки сразу включать трансляцию.
 */
@Serializable
internal data class SavedSos(
    val people: List<String> = emptyList(),
    val place: Boolean = false,
    val alert: SavedAlert? = null,
    val hidden: Boolean = false,
    val live: Boolean = false,
)

/**
 * Последний SOS.
 *
 * @property id номер.
 * @property at время нажатия.
 * @property people кому уходил.
 * @property ended отбой дан.
 * @property places сообщения с точкой или трансляцией: контакт и id. После отбоя они убираются или кончаются.
 */
@Serializable
internal data class SavedAlert(
    val id: String,
    val at: Long,
    val people: List<String>,
    val ended: Boolean = false,
    val places: Map<String, String> = emptyMap(),
)

/** Хранение; в тестах — в памяти. */
internal interface SosStore {
    /** Сохранённое и его изменения. */
    val saved: Flow<SavedSos>

    /** Меняет последнюю версию; сбой записи не мешает отправке. */
    suspend fun change(transform: (SavedSos) -> SavedSos)
}

/** Хранение в файле настроек [store]. */
internal class DataStoreSosStore(private val store: DataStore<Preferences>) : SosStore {
    override val saved: Flow<SavedSos> = store.data.map { it[KEY] }.distinctUntilChanged().map(::parse)

    override suspend fun change(transform: (SavedSos) -> SavedSos) {
        try {
            store.edit { it[KEY] = JSON.encodeToString(SavedSos.serializer(), transform(parse(it[KEY]))) }
        } catch (error: IOException) {
            AppLog.note("sos: запись не удалась (${error.javaClass.simpleName})")
        }
    }

    /** Повреждённая запись — никого не выбрано: случайному человеку SOS не уйдёт. */
    private fun parse(text: String?): SavedSos = try {
        text?.let { JSON.decodeFromString(SavedSos.serializer(), it) } ?: SavedSos()
    } catch (_: SerializationException) {
        SavedSos()
    }

    private companion object {
        /** Одна запись на всё. */
        val KEY = stringPreferencesKey(StorageKeys.Messages.SOS)
        val JSON = Json { ignoreUnknownKeys = true }
    }
}
