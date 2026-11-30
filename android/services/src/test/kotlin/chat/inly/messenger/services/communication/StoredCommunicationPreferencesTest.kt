/*
 * StoredCommunicationPreferencesTest.kt
 * Inly Android · Services · Тесты · Общение
 *
 * Что делает: проверяет локальные данные «Общения»: имя в одну строку, «Показывать моё имя» (по умолчанию включено),
 * метки контактов (пустая убирает), запись под ключами `communication.*` и чтение после перезапуска.
 * Зачем: имя и метки живут только на телефоне; потерянная метка — контакт без имени, другой ключ — потеря данных.
 * Связи: проверяет StoredCommunicationPreferences с testSettingsStore; ключи — StorageKeys.Communication.
 */

package chat.inly.messenger.services.communication

import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import chat.inly.messenger.core.constants.StorageKeys
import chat.inly.messenger.services.testing.testSettingsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** Тесты локальных данных «Общения». */
@OptIn(ExperimentalCoroutinesApi::class)
class StoredCommunicationPreferencesTest {
    /** Временная папка для файла настроек. */
    @get:Rule
    val folder = TemporaryFolder()

    /** Диспетчер теста. */
    private val dispatcher = StandardTestDispatcher()

    /** Область приложения на диспетчере теста. */
    private val appScope = CoroutineScope(dispatcher + SupervisorJob())

    /** Останавливает DataStore теста. */
    @After
    fun tearDown() {
        appScope.cancel()
    }

    /** Новая установка: данные прочитаны, имени нет, имя показывать можно. */
    @Test
    fun defaultsAfterFirstRead() = runTest(dispatcher) {
        // Когда: хранилище создано и прочитано.
        val preferences = StoredCommunicationPreferences(testSettingsStore(appScope, folder.root), appScope, dispatcher)
        assertFalse(preferences.prefs.value.isLoaded)
        advanceUntilIdle()

        // Тогда: загружено, имя не задано, показывать — да.
        val prefs = preferences.prefs.value
        assertTrue(prefs.isLoaded)
        assertNull(prefs.trimmedName)
        assertTrue(prefs.showName)
    }

    /** Имя чистится, метки добавляются и убираются пустой, всё пишется под ключами и читается заново. */
    @Test
    fun valuesPersistUnderKeysAndSurviveRestart() = runTest(dispatcher) {
        // Дано: прочитанное хранилище.
        val store = testSettingsStore(appScope, folder.root)
        val preferences = StoredCommunicationPreferences(store, appScope, dispatcher)
        advanceUntilIdle()

        // Когда: заданы имя, показ, свой язык и две метки, одна затем убрана.
        preferences.setDisplayName("  Аня \n Иванова ")
        preferences.setShowName(false)
        preferences.setMyLanguage("es")
        preferences.setLabel("c1", "Мама")
        preferences.setLabel("c2", "Коллега")
        preferences.setLabel("c2", "   ")
        advanceUntilIdle()

        // Тогда: поток чистый, на диске — ключи без изменений.
        assertEquals("Аня Иванова", preferences.prefs.value.trimmedName)
        assertEquals(mapOf("c1" to "Мама"), preferences.prefs.value.labels)
        // Записи на диске.
        val disk = store.data.first()
        assertEquals("Аня Иванова", disk[stringPreferencesKey("communication.displayName")])
        assertEquals(false, disk[booleanPreferencesKey("communication.showName")])
        assertEquals("es", disk[stringPreferencesKey(StorageKeys.Communication.MY_LANGUAGE)])
        assertEquals("""{"c1":"Мама"}""", disk[stringPreferencesKey(StorageKeys.Communication.CONTACT_LABELS)])

        // Когда: приложение перезапущено.
        val restarted = StoredCommunicationPreferences(store, appScope, dispatcher)
        advanceUntilIdle()

        // Тогда: всё прочитано.
        assertEquals(preferences.prefs.value, restarted.prefs.value)
    }

    /** Имя длиннее предела обрезается. */
    @Test
    fun longNameIsTruncated() = runTest(dispatcher) {
        // Дано: прочитанное хранилище.
        val preferences = StoredCommunicationPreferences(testSettingsStore(appScope, folder.root), appScope, dispatcher)
        advanceUntilIdle()

        // Когда: задано очень длинное имя.
        preferences.setDisplayName("я".repeat(100))

        // Тогда: ровно предел.
        assertEquals(CommunicationPreferences.MAX_NAME_LENGTH, preferences.prefs.value.displayName.length)
    }
}
