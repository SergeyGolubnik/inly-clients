/*
 * TransferReceiveViewModel.kt
 * Inly Android · Перенос на новый телефон · ViewModel нового телефона
 *
 * Что делает: запускает показ QR и ожидание старого телефона ядром переноса, выводит QR и этапы в состояние, а отказ
 * переводит в «код устарел», «нет связи» или «не удалось»; повтор и новый QR запускают ожидание заново.
 * Зачем: C-0065, ADR-070 — новый телефон сам показывает код, сам принимает учётную запись и переписку, экран только
 * рисует (MVVM, .tech/conventions.md §2).
 * Связи: TransferService (:services); TransferFailureDisplay; рисует TransferReceiveScreen. Аналог на iOS —
 * TransferReceiveViewModel.swift.
 */

package chat.inly.messenger.features.transfer

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import chat.inly.messenger.services.backend.BackendResult
import chat.inly.messenger.services.transfer.TransferService
import chat.inly.messenger.services.transfer.TransferStage
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * ViewModel нового телефона.
 *
 * @property transfer перенос по QR: ожидание старого телефона и приём учётной записи.
 */
public class TransferReceiveViewModel(private val transfer: TransferService) : ViewModel() {
    /** Изменяемое состояние экрана. */
    private val _uiState = MutableStateFlow(TransferReceiveUiState())

    /** Состояние экрана. */
    public val uiState: StateFlow<TransferReceiveUiState> = _uiState.asStateFlow()

    /** Корутина ожидания: отмена закрывает экран, не дожидаясь старого телефона. */
    private var pending: Job? = null

    /**
     * Начинает показ QR и ожидание старого телефона; экран зовёт его при показе, «Показать новый код» и
     * «Повторить» — снова.
     */
    public fun start() {
        pending?.cancel()
        _uiState.value = TransferReceiveUiState()
        pending = viewModelScope.launch {
            // Итог ожидания и приёма учётной записи.
            val result = transfer.receive(
                onQr = { qr -> _uiState.update { it.copy(qr = qr) } },
                onStage = { stage -> _uiState.update { it.copy(stage = stage) } },
            )
            when (result) {
                is BackendResult.Success -> _uiState.update {
                    it.copy(done = true, stage = TransferStage.DONE, historyImported = result.value.historyImported)
                }
                is BackendResult.Failure -> _uiState.update { it.copy(failure = result.error.receiveFailure()) }
            }
        }
    }

    /** «Отмена»: ожидание прерывается, экран закрывается обработчиком экрана. */
    public fun cancel() {
        pending?.cancel()
    }
}
