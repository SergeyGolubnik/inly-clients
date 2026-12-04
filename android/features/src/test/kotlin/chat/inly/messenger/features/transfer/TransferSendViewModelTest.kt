/*
 * TransferSendViewModelTest.kt
 * Inly Android · Тесты · Перенос на новый телефон · Старый телефон
 *
 * Что делает: проверяет, что чужой QR не уходит на сервер, подтверждение отправляет именно прочитанный код, отказ
 * `transfer_expired` показывается своим текстом, а после успеха кнопка стирания зовёт `eraseLocal()` ровно один раз и
 * не трогает сервер (`erase()`).
 * Зачем: старый телефон передаёт учётную запись только осознанно и стирает лишь себя (C-0065, ADR-070).
 * Связи: TransferSendViewModel, FakeTransferService, FakeDeviceDataEraser (:services).
 */

package chat.inly.messenger.features.transfer

import chat.inly.messenger.core.R
import chat.inly.messenger.core.l10n.UiText
import chat.inly.messenger.services.backend.BackendError
import chat.inly.messenger.services.backend.BackendErrorCode
import chat.inly.messenger.services.backend.BackendResult
import chat.inly.messenger.services.testing.FakeDeviceDataEraser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Тесты ViewModel старого телефона. */
@OptIn(ExperimentalCoroutinesApi::class)
class TransferSendViewModelTest {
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

    /** Чужой QR (приглашение) не зовёт отправку и не открывает вопрос. */
    @Test
    fun foreignQrDoesNotSend() = runTest {
        // Дано: экран старого телефона и код приглашения в кадре.
        val transfer = FakeTransferService()
        val viewModel = TransferSendViewModel(transfer, FakeDeviceDataEraser())

        // Когда: сканер отдал чужой код и пришло подтверждение.
        viewModel.onScanned("https://inly.chat/c/7K2M9QXA")
        viewModel.onConfirm(confirmed = true)
        advanceUntilIdle()

        // Тогда: сервер не звали, экран остался на объяснении.
        assertEquals(0, transfer.sendCalls)
        assertEquals(TransferSendStep.INTRO, viewModel.uiState.value.step)
    }

    /** Подтверждение отправляет ровно ту строку, которую прочитал сканер, и ведёт к итогу. */
    @Test
    fun confirmSendsScannedQr() = runTest {
        // Дано: экран и QR переноса в кадре.
        val transfer = FakeTransferService()
        val viewModel = TransferSendViewModel(transfer, FakeDeviceDataEraser())

        // Когда: код прочитан и перенос подтверждён.
        viewModel.onScanned(TEST_TRANSFER_QR)
        assertEquals(TransferSendStep.CONFIRM, viewModel.uiState.value.step)
        viewModel.onConfirm(confirmed = true)
        advanceUntilIdle()

        // Тогда: ушла эта же строка, экран на итоге.
        assertEquals(1, transfer.sendCalls)
        assertEquals(TEST_TRANSFER_QR, transfer.sentQr)
        assertEquals(TransferSendStep.DONE, viewModel.uiState.value.step)
    }

    /** Код устарел: свой текст, экран снова предлагает сканировать. */
    @Test
    fun expiredShowsItsText() = runTest {
        // Дано: сервер отвечает, что код устарел.
        val transfer = FakeTransferService(
            sendResult = BackendResult.Failure(
                BackendError.Http(status = GONE, code = BackendErrorCode.TRANSFER_EXPIRED, message = ""),
            ),
        )
        val viewModel = TransferSendViewModel(transfer, FakeDeviceDataEraser())

        // Когда: перенос подтверждён.
        viewModel.onScanned(TEST_TRANSFER_QR)
        viewModel.onConfirm(confirmed = true)
        advanceUntilIdle()

        // Тогда: текст «покажите новый код на новом телефоне», экран снова на объяснении.
        assertEquals(UiText.Res(R.string.transfer_send_expired), viewModel.uiState.value.failure)
        assertEquals(TransferSendStep.INTRO, viewModel.uiState.value.step)
    }

    /** После успеха «Стереть данные» зовёт только стирание телефона и ровно один раз. */
    @Test
    fun eraseLocalOnceAfterSuccess() = runTest {
        // Дано: перенос уже прошёл.
        val eraser = FakeDeviceDataEraser()
        val viewModel = TransferSendViewModel(FakeTransferService(), eraser)
        viewModel.onScanned(TEST_TRANSFER_QR)
        viewModel.onConfirm(confirmed = true)
        advanceUntilIdle()
        assertEquals(TransferSendStep.DONE, viewModel.uiState.value.step)

        // Когда: кнопку стирания нажали дважды.
        viewModel.onErase()
        viewModel.onErase()
        advanceUntilIdle()

        // Тогда: телефон стёрт один раз, сервер не трогали.
        assertEquals(1, eraser.eraseLocalCalls)
        assertEquals(0, eraser.eraseCalls)
        assertTrue(viewModel.uiState.value.erased)
    }

    /** Постоянные. */
    private companion object {
        /** HTTP-статус «код больше не действует». */
        const val GONE = 410
    }
}
