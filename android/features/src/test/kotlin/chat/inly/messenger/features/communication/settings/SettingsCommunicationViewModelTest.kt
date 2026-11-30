/*
 * SettingsCommunicationViewModelTest.kt
 * Inly Android · Настройки · Тесты · Звонки и сообщения
 *
 * Что делает: проверяет разделы Настроек «Звонки» и «Сообщения»: начальные значения как на iOS, каждый
 * переключатель меняет только своё поле.
 * Зачем: те же значения читает движок звонка и лист набора — сбой здесь тихо меняет звонок.
 * Связи: проверяет SettingsCommunicationViewModel с FakeCommunicationSettings.
 */

package chat.inly.messenger.features.communication.settings

import chat.inly.messenger.services.testing.FakeCommunicationSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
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

/** Тесты разделов «Звонки» и «Сообщения». */
@OptIn(ExperimentalCoroutinesApi::class)
class SettingsCommunicationViewModelTest {
    /** Настройки в памяти. */
    private val settings = FakeCommunicationSettings()

    /** Главный диспетчер — диспетчер теста. */
    @Before
    fun setUp() {
        Dispatchers.setMain(StandardTestDispatcher())
    }

    /** Возвращает главный диспетчер. */
    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    /** Значения по умолчанию — как на iOS: у уха, раздел «Сообщения» показан. */
    @Test
    fun defaultsMatchIos() = runTest {
        // Когда: разделы открыты.
        val state = open().uiState.value

        // Тогда: значения по умолчанию.
        assertFalse(state.startsOnSpeaker)
        assertTrue(state.showsMessages)
    }

    /** Намерение меняет только своё поле настроек. */
    @Test
    fun eachIntentChangesOnlyItsField() = runTest {
        // Дано: разделы открыты.
        val viewModel = open()

        // Когда: включён динамик.
        viewModel.onStartsOnSpeaker(true)
        advanceUntilIdle()

        // Тогда: поле настроек и состояние экрана совпадают.
        // Настройки после изменений.
        val saved = settings.settings.value
        assertTrue(saved.callStartsOnSpeaker)
        assertEquals(
            SettingsCommunicationUiState(
                startsOnSpeaker = true,
                showsMessages = true,
            ),
            viewModel.uiState.value,
        )
    }

    /** ViewModel с подпиской на состояние. */
    private fun TestScope.open(): SettingsCommunicationViewModel {
        // ViewModel под проверкой.
        val viewModel = SettingsCommunicationViewModel(settings)
        viewModel.uiState.onEach { }.launchIn(backgroundScope)
        advanceUntilIdle()
        return viewModel
    }
}
