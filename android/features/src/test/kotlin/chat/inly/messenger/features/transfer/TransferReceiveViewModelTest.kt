/*
 * TransferReceiveViewModelTest.kt
 * Inly Android · Тесты · Перенос на новый телефон · Новый телефон
 *
 * Что делает: проверяет, что QR из ядра попадает в состояние, этапы идут в состояние, а отказ «код устарел» (HTTP 408)
 * показывается как «Показать новый код» и повтор зовёт приём ещё раз.
 * Зачем: новый телефон обязан показать именно тот QR, который ждёт ядро, и не терять этапы переноса (C-0065, ADR-070).
 * Связи: TransferReceiveViewModel, FakeTransferService.
 */

package chat.inly.messenger.features.transfer

import chat.inly.messenger.services.backend.BackendError
import chat.inly.messenger.services.backend.BackendResult
import chat.inly.messenger.services.transfer.TransferStage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Тесты ViewModel нового телефона. */
@OptIn(ExperimentalCoroutinesApi::class)
class TransferReceiveViewModelTest {
    /** Главный диспетчер — диспетчер теста: ViewModel работает в своей области. */
    @Before
    fun setUp() {
        Dispatchers.setMain(StandardTestDispatcher())
    }

    /** Возвращает главный диспетчер. */
    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    /** QR, который ядро отдало в `onQr`, попадает в состояние экрана. */
    @Test
    fun qrReachesState() = runTest {
        // Дано: ядро переноса готово показать код.
        val transfer = FakeTransferService()
        val viewModel = TransferReceiveViewModel(transfer)

        // Когда: экран показан.
        viewModel.start()
        advanceUntilIdle()

        // Тогда: в состоянии строка QR ядра, приём позван один раз.
        assertEquals(TEST_TRANSFER_QR, viewModel.uiState.value.qr)
        assertEquals(1, transfer.receiveCalls)
    }

    /** Этапы, которые сообщает ядро, доходят до состояния по порядку. */
    @Test
    fun stagesReachState() = runTest {
        // Дано: ядро проходит отправку, передачу учётной записи и сохранение переписки.
        val transfer = FakeTransferService(
            stages = listOf(TransferStage.SENDING, TransferStage.HANDOVER, TransferStage.IMPORTING),
        )
        val viewModel = TransferReceiveViewModel(transfer)
        // Этапы, которые увидел экран.
        val seen = mutableListOf<TransferStage>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect { state -> seen += state.stage }
        }

        // Когда: экран показан и перенос прошёл.
        viewModel.start()
        advanceUntilIdle()

        // Тогда: каждый этап ядра был в состоянии, итог — «готово».
        assertTrue(seen.containsAll(listOf(TransferStage.SENDING, TransferStage.HANDOVER, TransferStage.IMPORTING)))
        assertEquals(TransferStage.DONE, viewModel.uiState.value.stage)
        assertTrue(viewModel.uiState.value.done)
    }

    /** Срок ожидания QR вышел (HTTP 408): «код устарел», повтор зовёт приём второй раз. */
    @Test
    fun expiredCanStartAgain() = runTest {
        // Дано: сервер больше не ждёт — код устарел.
        val transfer = FakeTransferService(
            receiveResult = BackendResult.Failure(BackendError.Http(status = HTTP_TIMEOUT, code = null, message = "")),
        )
        val viewModel = TransferReceiveViewModel(transfer)

        // Когда: экран показан, затем нажато «Показать новый код».
        viewModel.start()
        advanceUntilIdle()
        assertEquals(TransferFailure.EXPIRED, viewModel.uiState.value.failure)
        viewModel.start()
        advanceUntilIdle()

        // Тогда: приём позван второй раз, новый отказ снова ждёт решения.
        assertEquals(2, transfer.receiveCalls)
        assertEquals(TransferFailure.EXPIRED, viewModel.uiState.value.failure)
    }

    /** Постоянные. */
    private companion object {
        /** HTTP-статус «истёк срок ожидания QR». */
        const val HTTP_TIMEOUT = 408
    }
}
