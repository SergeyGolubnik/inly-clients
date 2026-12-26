/*
 * StoredAppearanceSettingsTest.kt
 * Inly Android · Services · Тесты · Настройки
 *
 * Что делает: проверяет тему оформления: значения как на iOS, «как в системе» без записи и при чужом значении,
 * какая тема тёмная, запись под ключом iOS и чтение после перезапуска.
 * Зачем: потерянный выбор темы или другой ключ — пользователь снова видит не ту тему; значения общие с iOS.
 * Связи: проверяет AppAppearance и StoredAppearanceSettings с testSettingsStore; ключ — Settings.APPEARANCE.
 */

package chat.inly.messenger.services.settings

import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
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
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** Тесты темы оформления. */
@OptIn(ExperimentalCoroutinesApi::class)
class StoredAppearanceSettingsTest {
    /** Временная папка для файла настроек; удаляется после теста. */
    @get:Rule
    val folder = TemporaryFolder()

    /** Диспетчер теста: на нём идут и тест, и чтение-запись DataStore. */
    private val dispatcher = StandardTestDispatcher()

    /** Область приложения на диспетчере теста. */
    private val appScope = CoroutineScope(dispatcher + SupervisorJob())

    /** Останавливает DataStore теста. */
    @After
    fun tearDown() {
        appScope.cancel()
    }

    /** Значения в хранилище и ключ — как в iOS `AppAppearance`. */
    @Test
    fun wireValuesMatchIos() {
        // Тогда: три варианта в порядке выбора и ключ записи.
        assertEquals(listOf("system", "light", "dark"), AppAppearance.entries.map { it.wire })
        assertEquals("ui.appearance", StorageKeys.Settings.APPEARANCE)
    }

    /** Нет записи или чужое значение — «как в системе». */
    @Test
    fun unknownWireIsSystem() {
        // Тогда: разбор без записи, с чужим и с верным значением.
        assertEquals(AppAppearance.SYSTEM, AppAppearance.fromWire(null))
        assertEquals(AppAppearance.SYSTEM, AppAppearance.fromWire("sepia"))
        assertEquals(AppAppearance.DARK, AppAppearance.fromWire("dark"))
    }

    /** Светлая и тёмная не зависят от системы, «как в системе» следует за ней. */
    @Test
    fun darkFollowsChoice() {
        // Тогда: тёмная ли тема при светлой и тёмной системе.
        assertFalse(AppAppearance.SYSTEM.isDark(systemIsDark = false))
        assertTrue(AppAppearance.SYSTEM.isDark(systemIsDark = true))
        assertFalse(AppAppearance.LIGHT.isDark(systemIsDark = true))
        assertTrue(AppAppearance.DARK.isDark(systemIsDark = false))
    }

    /** Выбор виден сразу, пишется под ключом iOS и читается новым хранилищем после перезапуска. */
    @Test
    fun choicePersistsUnderIosKey() = runTest(dispatcher) {
        // Дано: новая установка — «как в системе».
        val store = testSettingsStore(appScope, folder.root)
        val settings = StoredAppearanceSettings(store, appScope, dispatcher)
        advanceUntilIdle()
        assertEquals(AppAppearance.SYSTEM, settings.appearance.value)

        // Когда: выбрана светлая.
        settings.setAppearance(AppAppearance.LIGHT)
        advanceUntilIdle()

        // Тогда: поток показывает её, а на диске — значение iOS под ключом iOS.
        assertEquals(AppAppearance.LIGHT, settings.appearance.value)
        assertEquals("light", store.data.first()[stringPreferencesKey("ui.appearance")])
    }

    /** Выбор, записанный раньше, читается при создании настроек. */
    @Test
    fun storedChoiceIsRead() = runTest(dispatcher) {
        // Дано: на диске записана тёмная тема.
        val store = testSettingsStore(appScope, folder.root)
        store.edit { it[stringPreferencesKey(StorageKeys.Settings.APPEARANCE)] = "dark" }

        // Когда: настройки созданы заново.
        val settings = StoredAppearanceSettings(store, appScope, dispatcher)
        advanceUntilIdle()

        // Тогда: тема прочитана.
        assertEquals(AppAppearance.DARK, settings.appearance.value)
    }

    /** Режим чтения (C-0126) пишется под ключами iOS и читается после перезапуска; тему не трогает. */
    @Test
    fun readingPersistsUnderIosKeys() = runTest(dispatcher) {
        // Дано: обычный вид.
        val store = testSettingsStore(appScope, folder.root)
        val settings = StoredAppearanceSettings(store, appScope, dispatcher)
        advanceUntilIdle()
        assertEquals(ReadingSettings(), settings.reading.value)

        // Когда: всё включено.
        val wanted = ReadingSettings(ReadingTextSize.HUGE, highContrast = true, boldText = true)
        settings.setReading(wanted)
        advanceUntilIdle()

        // Тогда: на диске ключи iOS, новые настройки читают то же.
        assertEquals("huge", store.data.first()[stringPreferencesKey("ui.reading.size")])
        assertEquals(true, store.data.first()[booleanPreferencesKey("ui.reading.contrast")])
        assertEquals(true, store.data.first()[booleanPreferencesKey("ui.reading.bold")])
        val again = StoredAppearanceSettings(store, appScope, dispatcher)
        advanceUntilIdle()
        assertEquals(wanted, again.reading.value)
        assertEquals(AppAppearance.SYSTEM, again.appearance.value)
    }
}
