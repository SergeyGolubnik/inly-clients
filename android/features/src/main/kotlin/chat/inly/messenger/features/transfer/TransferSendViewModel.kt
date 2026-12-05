/*
 * TransferSendViewModel.kt
 * Inly Android · Перенос на новый телефон · ViewModel старого телефона
 *
 * Что делает: ведёт старый телефон: читает QR переноса из сканера, спрашивает подтверждение, отдаёт учётную запись и
 * переписку ядру переноса, показывает этапы и отказы, а по кнопке стирает данные только этого телефона.
 * Зачем: C-0065, ADR-070 — после успеха токен телефона перестаёт действовать, данные стираются решением человека
 * (только `eraseLocal()`, сервер не трогается).
 * Связи: TransferService, DeviceDataEraser (:services); TransferFailureDisplay; рисует TransferSendScreen. Аналог на
 * iOS — TransferSendViewModel.swift.
 */

package chat.inly.messenger.features.transfer

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import chat.inly.messenger.services.backend.BackendResult
import chat.inly.messenger.services.backend.DeviceDataEraser
import chat.inly.messenger.services.transfer.TransferService
import chat.inly.messenger.services.transfer.TransferStage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * ViewModel старого телефона.
 *
 * @property transfer перенос по QR: заявка, пакет переписки, передача учётной записи.
 * @property eraser стирание данных только на этом телефоне после переноса.
 */
public class TransferSendViewModel(
    private val transfer: TransferService,
    private val eraser: DeviceDataEraser,
) : ViewModel() {
    /** Изменяемое состояние экрана. */
    private val _uiState = MutableStateFlow(TransferSendUiState())

    /** Состояние экрана. */
    public val uiState: StateFlow<TransferSendUiState> = _uiState.asStateFlow()

    /** «Сканировать код»: открывает камеру. */
    public fun onStartScan() {
        _uiState.update { it.copy(scanning = true, failure = null) }
        // Пульт (только отладочная сборка задаёт код): QR нового телефона вместо камеры — у эмулятора её нет.
        debugScanCode?.let { code ->
            debugScanCode = null
            onScanned(code)
        }
    }

    /** Код из кадра: подходит только QR переноса, чужой пропускается молча. */
    public fun onScanned(text: String) {
        if (!text.startsWith(TRANSFER_QR_PREFIX)) return
        // Камера гаснет: код прочитан, дальше — вопрос.
        _uiState.update {
            it.copy(scanning = false, scanned = text, step = TransferSendStep.CONFIRM, failure = null)
        }
    }

    /** Ответ на вопрос «Перенести учётную запись?». */
    public fun onConfirm(confirmed: Boolean) {
        if (!confirmed) {
            // Отказ: снова к сканеру, прочитанный код забыт.
            _uiState.update { it.copy(step = TransferSendStep.INTRO, scanned = null, scanning = true) }
            return
        }
        val qr = _uiState.value.scanned ?: return
        send(qr)
    }

    /** «Сканировать снова» после отказа. */
    public fun onScanAgain() {
        _uiState.value = TransferSendUiState(scanning = true)
    }

    /** «Стереть данные на этом телефоне»: сервер не трогается, приложение как после установки. */
    public fun onErase() {
        if (_uiState.value.erasing || _uiState.value.erased) return
        _uiState.update { it.copy(erasing = true) }
        viewModelScope.launch {
            eraser.eraseLocal()
            // Итог стирания — как «Данные удалены» в Настройках: кнопка больше не действует.
            _uiState.update { it.copy(erasing = false, erased = true) }
        }
    }

    /** Отдаёт учётную запись и переписку по QR [qr]. */
    private fun send(qr: String) {
        _uiState.update { it.copy(step = TransferSendStep.SENDING, scanned = null, failure = null) }
        viewModelScope.launch {
            // Итог отправки: пакет переписки и передача учётной записи.
            val result = transfer.send(qr) { stage -> _uiState.update { it.copy(stage = stage) } }
            when (result) {
                is BackendResult.Success -> _uiState.update {
                    it.copy(step = TransferSendStep.DONE, stage = TransferStage.DONE)
                }
                is BackendResult.Failure -> _uiState.update {
                    it.copy(step = TransferSendStep.INTRO, failure = result.error.sendFailure())
                }
            }
        }
    }

    /** Постоянные значения старого телефона и код QR для пульта. */
    public companion object {
        /** Префикс QR переноса — тот же, что разбирает `TransferQr` в :services. */
        private const val TRANSFER_QR_PREFIX = "inly://transfer?"

        /** Код переноса для следующего запуска сканера; задаёт только отладочная сборка (`adoptDebugScan`). */
        @Volatile
        public var debugScanCode: String? = null
    }
}
