/*
 * SettingsViewModelTest.kt
 * Inly Android · Тесты · Настройки
 *
 * Что делает: проверяет Настройки: раздел «Уведомления» (выключатель, строки «Включить» и «Открыть настройки
 * телефона», пояснение), «Оформление» и «Мои данные».
 * Зачем: отказ от советов должен доходить до сервисов, а строки действий — появляться только там, где они что-то
 * сделают. «Мои данные»: вопрос перед удалением и итог на кнопке.
 * Связи: SettingsViewModel, FakePushService, FakeDeviceDataEraser, FakeAppearanceSettings.
 */

package chat.inly.messenger.features.settings

import app.cash.turbine.test
import chat.inly.messenger.core.R
import chat.inly.messenger.core.l10n.UiText
import chat.inly.messenger.features.settings.model.SettingsDeleteState
import chat.inly.messenger.services.backend.BackendError
import chat.inly.messenger.services.backend.BackendResult
import chat.inly.messenger.services.push.PushPermission
import chat.inly.messenger.services.push.PushState
import chat.inly.messenger.services.settings.AppAppearance
import chat.inly.messenger.services.testing.FakeAppearanceSettings
import chat.inly.messenger.services.testing.FakeChatPreferences
import chat.inly.messenger.services.testing.FakeDeviceDataEraser
import chat.inly.messenger.services.testing.FakePushService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Тесты ViewModel Настроек. */
@OptIn(ExperimentalCoroutinesApi::class)
class SettingsViewModelTest {
    /** Главный диспетчер — диспетчер теста: ViewModel строит состояние в своей области. */
    @Before
    fun setUp() {
        Dispatchers.setMain(StandardTestDispatcher())
    }

    /** Возвращает главный диспетчер. */
    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    /** Система ещё не спрашивала — «Включить уведомления», пояснение о советах. */
    @Test
    fun notDeterminedOffersEnable() {
        // Когда: разрешение ещё не спрашивали, советы включены.
        val state = SettingsViewModel.uiStateOf(PushState(permission = PushPermission.NOT_DETERMINED))

        // Тогда: выключатель включён, строка «Включить», без перехода в настройки телефона.
        assertTrue(state.tipsEnabled)
        assertTrue(state.showsEnableNotifications)
        assertFalse(state.showsNotificationSettings)
        assertEquals(UiText.Res(R.string.settings_notifications_footer), state.notificationsFooter)
    }

    /** Уведомления выключены в настройках телефона — «Открыть настройки телефона» и пояснение об этом. */
    @Test
    fun deniedOffersSystemSettings() {
        // Когда: уведомления запрещены, советы выключены.
        val state = SettingsViewModel.uiStateOf(PushState(permission = PushPermission.DENIED, marketing = false))

        // Тогда: выключатель выключен, переход в настройки телефона, пояснение «выключены».
        assertFalse(state.tipsEnabled)
        assertFalse(state.showsEnableNotifications)
        assertTrue(state.showsNotificationSettings)
        assertEquals(UiText.Res(R.string.settings_notifications_footerDenied), state.notificationsFooter)
    }

    /** Выключатели и «Включить уведомления» доходят до сервисов; экран виден — разрешение перечитывается. */
    @Test
    fun togglesReachServices() {
        // Дано: пуши в памяти.
        val push = FakePushService()
        val viewModel = viewModelOf(push = push) // ViewModel Настроек

        // Когда: экран виден, советы выключены, уведомления включаются.
        viewModel.onAppear()
        viewModel.onTipsChange(false)
        viewModel.onEnableNotifications()

        // Тогда: сервисы получили всё по порядку.
        assertEquals(listOf("refresh", "setTips(false)", "requestPermission"), push.calls)
    }

    /** «Удалить мои данные»: вопрос, затем удаление и итог на кнопке; «Отмена» ничего не удаляет. */
    @Test
    fun deleteAsksThenErases() = runTest {
        // Дано: удаление в памяти.
        val eraser = FakeDeviceDataEraser()
        val viewModel = viewModelOf(eraser = eraser) // ViewModel Настроек

        viewModel.uiState.test {
            // Когда: «Удалить», затем «Отмена».
            viewModel.onDeleteData()
            viewModel.onDeleteAnswered(confirmed = false)
            // Тогда: ничего не удалено.
            assertEquals(0, eraser.eraseCalls)

            // Когда: «Удалить» и «Удалить».
            viewModel.onDeleteData()
            viewModel.onDeleteAnswered(confirmed = true)
            advanceUntilIdle()

            // Тогда: удалено один раз, кнопка говорит «Данные удалены», вопроса нет.
            assertEquals(1, eraser.eraseCalls)
            assertEquals(SettingsDeleteState.Done, expectMostRecentItem().deleteState)
        }
    }

    /** Отказ сервера — кнопка «Не удалось» и снова доступна. */
    @Test
    fun deleteFailureShowsReason() = runTest {
        // Дано: сервер недоступен.
        val eraser = FakeDeviceDataEraser(BackendResult.Failure(BackendError.Network))
        val viewModel = viewModelOf(eraser = eraser) // ViewModel Настроек

        viewModel.uiState.test {
            // Когда: удаление подтверждено.
            viewModel.onDeleteData()
            viewModel.onDeleteAnswered(confirmed = true)
            advanceUntilIdle()

            // Тогда: итог — отказ сети.
            assertEquals(SettingsDeleteState.Failed(BackendError.Network), expectMostRecentItem().deleteState)
        }
    }

    /** Тема: состояние показывает сохранённый вариант, выбор доходит до настроек и сразу виден. */
    @Test
    fun appearanceReachesSettings() = runTest {
        // Дано: сохранена тёмная тема.
        val appearance = FakeAppearanceSettings(AppAppearance.DARK)
        val viewModel = viewModelOf(appearance = appearance) // ViewModel Настроек

        viewModel.uiState.test {
            advanceUntilIdle()
            // Тогда: экран показывает тёмную.
            assertEquals(AppAppearance.DARK, expectMostRecentItem().appearance)

            // Когда: выбрана светлая.
            viewModel.look.setAppearance(AppAppearance.LIGHT)
            advanceUntilIdle()

            // Тогда: тема записана и показана.
            assertEquals(AppAppearance.LIGHT, appearance.appearance.value)
            assertEquals(AppAppearance.LIGHT, expectMostRecentItem().appearance)
        }
    }

    /** ViewModel Настроек на фейках. */
    private fun viewModelOf(
        push: FakePushService = FakePushService(),
        eraser: FakeDeviceDataEraser = FakeDeviceDataEraser(),
        appearance: FakeAppearanceSettings = FakeAppearanceSettings(),
    ): SettingsViewModel = SettingsViewModel(
        appearance = appearance,
        push = push,
        eraser = eraser,
        chats = FakeChatPreferences(),
    )
}
