/*
 * TestSettingsStore.kt
 * Inly Android · Services · Тесты · Хранилище настроек
 *
 * Что делает: создаёт для теста настоящий Preferences DataStore во временном файле.
 * Зачем: сервисы согласия, онбординга и настроек проверяются на том же хранилище, что и в приложении: запись
 * действительно уходит в файл и читается обратно, а время идёт по часам теста.
 * Связи: используют StoredConsentServiceTest, StoredOnboardingServiceTest, DataStoreAppSettingsTest.
 */

package chat.inly.messenger.services.testing

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import kotlinx.coroutines.CoroutineScope
import java.io.File

/**
 * Хранилище настроек в файле `settings.preferences_pb` папки [folder].
 *
 * @param scope область на диспетчере теста, в которой DataStore читает и пишет файл. Фоновая область теста
 * (`backgroundScope`) подходит, только если тест сам ждёт значение (`first()`), а не `advanceUntilIdle`.
 */
internal fun testSettingsStore(scope: CoroutineScope, folder: File): DataStore<Preferences> =
    PreferenceDataStoreFactory.create(scope = scope) { File(folder, "settings.preferences_pb") }
