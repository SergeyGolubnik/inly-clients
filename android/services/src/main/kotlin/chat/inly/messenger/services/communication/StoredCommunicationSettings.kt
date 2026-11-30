/*
 * StoredCommunicationSettings.kt
 * Inly Android · Services · Общение
 *
 * Что делает: хранит настройки звонков в DataStore и отдаёт их потоком; значения по умолчанию — как на iOS.
 * Зачем: выбор переживает перезапуск; поток сразу показывает новое значение, запись идёт в фоне.
 * Связи: реализует CommunicationSettings; ключи — StorageKeys.Communication; значения — CommunicationSettingsState.
 */

package chat.inly.messenger.services.communication

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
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
import java.io.IOException

/**
 * Настройки звонков и сообщений в DataStore.
 *
 * @property store хранилище настроек приложения.
 * @property scope область записи.
 * @property io диспетчер диска.
 */
internal class StoredCommunicationSettings(
    private val store: DataStore<Preferences>,
    private val scope: CoroutineScope,
    private val io: CoroutineDispatcher,
) : CommunicationSettings {
    /** Текущие значения. */
    private val state = MutableStateFlow(CommunicationSettingsState())

    /** Текущие значения только для чтения. */
    override val settings: StateFlow<CommunicationSettingsState> = state.asStateFlow()

    init {
        // Чтение с диска — один раз при старте; до него действуют значения по умолчанию.
        scope.launch(io) {
            // Записи настроек или пустые при ошибке диска.
            val stored = store.data.catch { error ->
                if (error !is IOException) throw error
                emit(emptyPreferences())
            }.first()
            state.update { current ->
                current.copy(
                    isLoaded = true,
                    callStartsOnSpeaker = stored[STARTS_ON_SPEAKER] ?: current.callStartsOnSpeaker,
                )
            }
        }
    }

    /** Меняет значения и пишет их на диск. */
    override fun update(change: (CommunicationSettingsState) -> CommunicationSettingsState) {
        // Значения после изменения.
        val next = state.updateAndGet(change)
        scope.launch(io) {
            try {
                store.edit { preferences ->
                    preferences[STARTS_ON_SPEAKER] = next.callStartsOnSpeaker
                }
            } catch (error: IOException) {
                AppLog.note("общение: настройки не записаны (${error.javaClass.simpleName})")
            }
        }
    }

    /** Ключи записей. */
    private companion object {
        /** Звонок начинается на динамике. */
        val STARTS_ON_SPEAKER = booleanPreferencesKey(StorageKeys.Communication.CALL_STARTS_ON_SPEAKER)
    }
}
