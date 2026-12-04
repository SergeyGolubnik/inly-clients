/*
 * RecoverySettingsViewModelTest.kt
 * Inly Android · Тесты · Резервная фраза
 *
 * Что делает: проверяет раздел «Резервная фраза»: состояние из `status()`, вопрос перед выключением и выключение
 * фразы вместе с новым состоянием раздела.
 * Зачем: выключение без вопроса и без ответа сервера оставляло бы фразу включённой (C-0050, ADR-069).
 * Связи: RecoverySettingsViewModel, FakeRecovery.
 */

package chat.inly.messenger.features.recovery

import chat.inly.messenger.services.backend.BackendError
import chat.inly.messenger.services.backend.BackendResult
import chat.inly.messenger.services.recovery.RecoveryPhrase
import chat.inly.messenger.services.recovery.RecoveryStatus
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
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Тесты ViewModel раздела «Резервная фраза». */
@OptIn(ExperimentalCoroutinesApi::class)
class RecoverySettingsViewModelTest {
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

    /** Фраза не создана: раздел это показывает, «Создать фразу» открывает поток с 12 словами. */
    @Test
    fun emptyStatusStartsCreateFlow() = runTest {
        // Дано: фразы на сервере нет.
        val viewModel = RecoverySettingsViewModel(FakeRecovery())

        viewModel.onAppear()
        advanceUntilIdle()
        // Тогда: состояние «не создана».
        assertFalse(viewModel.uiState.value.enabled)

        // Когда: «Создать фразу».
        viewModel.onCreate()

        // Тогда: открыт поток создания с 12 словами.
        assertEquals(RecoveryCreateStep.INTRO, viewModel.create.state.value?.step)
        assertEquals(RecoveryPhrase.WORD_COUNT, viewModel.create.state.value?.words?.size ?: NOTHING)
    }

    /** «Выключить»: сперва вопрос, после ответа — вызов сервера и состояние «не создана». */
    @Test
    fun disableAsksThenTurnsOff() = runTest {
        // Дано: фраза создана.
        val recovery = FakeRecovery(statusResult = BackendResult.Success(RecoveryStatus(enabled = true)))
        val viewModel = RecoverySettingsViewModel(recovery)
        viewModel.onAppear()
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.enabled)

        // Когда: «Выключить» и «Отмена».
        viewModel.onDisableRequest()
        assertTrue(viewModel.uiState.value.confirmsDisable)
        viewModel.onDisableAnswered(confirmed = false)

        // Тогда: ничего не выключено, вопроса нет.
        assertEquals(0, recovery.disableCalls)
        assertFalse(viewModel.uiState.value.confirmsDisable)

        // Когда: «Выключить» и «Выключить».
        viewModel.onDisableRequest()
        viewModel.onDisableAnswered(confirmed = true)
        advanceUntilIdle()

        // Тогда: сервер выключил фразу, раздел это показывает.
        assertEquals(1, recovery.disableCalls)
        assertFalse(viewModel.uiState.value.enabled)
    }

    /** Отказ сервера на выключении: причина под разделом, фраза остаётся включённой. */
    @Test
    fun disableFailureShowsReason() = runTest {
        // Дано: фраза создана, сервер недоступен.
        val recovery = FakeRecovery(
            statusResult = BackendResult.Success(RecoveryStatus(enabled = true)),
            disableResult = BackendResult.Failure(BackendError.Network),
        )
        val viewModel = RecoverySettingsViewModel(recovery)
        viewModel.onAppear()
        advanceUntilIdle()

        // Когда: выключение подтверждено.
        viewModel.onDisableRequest()
        viewModel.onDisableAnswered(confirmed = true)
        advanceUntilIdle()

        // Тогда: раздел показывает отказ, фраза всё ещё включена.
        assertNotNull(viewModel.uiState.value.failure)
        assertTrue(viewModel.uiState.value.enabled)
    }

    /** Постоянные. */
    private companion object {
        /** Значение «слов нет» для сравнения размеров. */
        const val NOTHING = -1
    }
}
