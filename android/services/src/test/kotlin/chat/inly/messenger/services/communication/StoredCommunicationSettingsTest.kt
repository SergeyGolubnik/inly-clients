/*
 * StoredCommunicationSettingsTest.kt
 * Inly Android · Services · Тесты · Общение
 *
 * Что делает: проверяет настройки звонков на настоящем DataStore: значения по умолчанию, как на iOS, запись и чтение
 * после повторного открытия.
 * Зачем: «Начинать звонок на динамике» не должно сбрасываться после перезапуска.
 * Связи: проверяет StoredCommunicationSettings и CommunicationSettingsState.
 */

package chat.inly.messenger.services.communication

import chat.inly.messenger.services.testing.testSettingsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** Тесты настроек звонков и сообщений. */
@OptIn(ExperimentalCoroutinesApi::class)
class StoredCommunicationSettingsTest {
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

    /** Без записей: звонок начинается у уха (как на iOS). */
    @Test
    fun defaultsMatchIos() = runTest(dispatcher) {
        // Дано: чистый файл настроек.
        val settings = StoredCommunicationSettings(testSettingsStore(appScope, folder.root), appScope, dispatcher)

        // Когда: чтение с диска закончилось.
        advanceUntilIdle()

        // Тогда: значения по умолчанию.
        // Значения после чтения.
        val state = settings.settings.value
        assertTrue(state.isLoaded)
        assertFalse(state.callStartsOnSpeaker)
    }

    /** Выбор переживает повторное открытие файла. */
    @Test
    fun valuesSurviveReopening() = runTest(dispatcher) {
        // Дано: изменена настройка звонка.
        val store = testSettingsStore(appScope, folder.root)
        val first = StoredCommunicationSettings(store, appScope, dispatcher)
        advanceUntilIdle()
        first.update { it.copy(callStartsOnSpeaker = true) }
        advanceUntilIdle()
        assertTrue(first.settings.value.callStartsOnSpeaker)

        // Когда: те же настройки открыты новым объектом.
        val second = StoredCommunicationSettings(store, appScope, dispatcher)
        advanceUntilIdle()

        // Тогда: значение на месте.
        // Значения после чтения.
        val state = second.settings.value
        assertTrue(state.callStartsOnSpeaker)
    }
}
