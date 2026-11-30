/*
 * StoredOnboardingServiceTest.kt
 * Inly Android · Services · Тесты · Онбординг
 *
 * Что делает: проверяет сервис онбординга на настоящем DataStore: первый запуск открывает онбординг, завершение
 * запоминается и переживает перезапуск, флаги скриншотов онбординг не показывают, флаг первого запуска
 * сбрасывает отметку.
 * Зачем: онбординг показывается один раз; показ при каждом запуске или его пропуск у новой установки — ошибки,
 * которые видит каждый пользователь.
 * Связи: проверяет StoredOnboardingService с testSettingsStore и FakeDispatcherProvider.
 */

package chat.inly.messenger.services.onboarding

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import chat.inly.messenger.core.constants.StorageKeys
import chat.inly.messenger.core.contracts.LaunchOption
import chat.inly.messenger.core.contracts.LaunchOptions
import chat.inly.messenger.services.testing.FakeDispatcherProvider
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
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** Тесты сервиса онбординга. */
@OptIn(ExperimentalCoroutinesApi::class)
class StoredOnboardingServiceTest {
    /** Временная папка для файла настроек; удаляется после теста. */
    @get:Rule
    val folder = TemporaryFolder()

    /** Аналитика теста. */

    /** Диспетчер теста: на нём идут и тест, и «главный поток» сервиса, и чтение-запись DataStore. */
    private val dispatcher = StandardTestDispatcher()

    /**
     * Область приложения на диспетчере теста. Не фоновая область теста (`backgroundScope`): её задачи
     * `advanceUntilIdle` не дожидается, а чтение настроек — как раз то, чего тест ждёт.
     */
    private val appScope = CoroutineScope(dispatcher + SupervisorJob())

    /** Останавливает DataStore и сервисы теста. */
    @After
    fun tearDown() {
        appScope.cancel()
    }

    /** До чтения отметки состояние неизвестно; на новой установке онбординг открывается. */
    @Test
    fun firstLaunchPresentsOnboarding() = runTest(dispatcher) {
        // Когда: сервис создан, чтение ещё не шло.
        val service = service(store())
        assertEquals(OnboardingState(isSeen = null, isPresented = false), service.state.value)

        // Тогда: после чтения онбординг открыт.
        advanceUntilIdle()
        assertEquals(OnboardingState(isSeen = false, isPresented = true), service.state.value)
    }

    /** Завершение закрывает онбординг и записывает отметку; после перезапуска он не показывается. */
    @Test
    fun finishIsRememberedAcrossRestart() = runTest(dispatcher) {
        // Дано: онбординг открыт при первом запуске.
        val store = store()
        val service = service(store)
        advanceUntilIdle()

        // Когда: онбординг пройден.
        service.finish()
        advanceUntilIdle()

        // Тогда: он закрыт, отметка на диске; новый сервис на том же хранилище его не открывает.
        assertEquals(OnboardingState(isSeen = true, isPresented = false), service.state.value)
        assertEquals(true, store.data.first()[SEEN_KEY])
        // «Перезапуск»: новый сервис на том же хранилище.
        val restarted = service(store)
        advanceUntilIdle()
        assertEquals(OnboardingState(isSeen = true, isPresented = false), restarted.state.value)
    }

    /** Флаги скриншотов и UI-тестов онбординг не показывают, но и пройденным его не считают. */
    @Test
    fun screenshotOptionsSkipOnboarding() = runTest(dispatcher) {
        // Дано: одно хранилище новой установки на все запуски.
        val store = store()
        for (skipping in listOf(LaunchOption.DEMO, LaunchOption.OPEN_PAYWALL, LaunchOption.SKIP_ONBOARDING)) {
            // Когда: приложение запущено с флагом.
            val service = service(store) { option -> option == skipping }
            advanceUntilIdle()

            // Тогда: онбординг закрыт, отметки «показан» нет.
            assertEquals(OnboardingState(isSeen = false, isPresented = false), service.state.value)
        }
    }

    /** Флаг FIRST_LAUNCH сбрасывает отметку: онбординг — как у новой установки. */
    @Test
    fun firstLaunchOptionResetsSeenMark() = runTest(dispatcher) {
        // Дано: онбординг пройден раньше.
        val store = store()
        store.edit { it[SEEN_KEY] = true }

        // Когда: приложение запущено с флагом первого запуска.
        val service = service(store) { option -> option == LaunchOption.FIRST_LAUNCH }
        advanceUntilIdle()

        // Тогда: онбординг снова открыт.
        assertEquals(OnboardingState(isSeen = false, isPresented = true), service.state.value)
    }

    /** Онбординг закрыли раньше, чем дочиталась отметка: чтение не открывает его заново. */
    @Test
    fun finishBeforeLoadWins() = runTest(dispatcher) {
        // Дано: сервис создан, чтение ещё не шло.
        val service = service(store())

        // Когда: завершение пришло до чтения.
        service.finish()
        advanceUntilIdle()

        // Тогда: онбординг закрыт и считается показанным.
        assertEquals(OnboardingState(isSeen = true, isPresented = false), service.state.value)
    }

    /** Хранилище настроек во временном файле; работает в области приложения теста. */
    private fun store(): DataStore<Preferences> = testSettingsStore(appScope, folder.root)

    /** Сервис онбординга на хранилище [store]; главный поток — диспетчер теста. */
    private fun service(
        store: DataStore<Preferences>,
        launchOptions: LaunchOptions = LaunchOptions.NONE,
    ): StoredOnboardingService = StoredOnboardingService(
        store = store,
        scope = appScope,
        dispatchers = FakeDispatcherProvider(dispatcher),
        launchOptions = launchOptions,
    )

    /** Данные тестов. */
    private companion object {
        /** Ключ отметки «показан» — тот же, что в боевом коде. */
        val SEEN_KEY = booleanPreferencesKey(StorageKeys.Settings.ONBOARDING_SEEN)
    }
}
