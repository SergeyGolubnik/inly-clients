/*
 * TransferReceiveUiState.kt
 * Inly Android · Перенос на новый телефон · Состояние нового телефона
 *
 * Что делает: описывает экран «Перенос на этот телефон»: строка QR для старого телефона, этап переноса, отказ и итог.
 * Зачем: экран рисует состояние и ничего не решает сам (MVVM, .tech/conventions.md §2); C-0065, ADR-070.
 * Связи: создаёт TransferReceiveViewModel; рисует TransferReceiveScreen. Аналог на iOS — TransferReceiveUiState.swift.
 */

package chat.inly.messenger.features.transfer

import androidx.compose.runtime.Immutable
import chat.inly.messenger.services.transfer.TransferStage

/**
 * Состояние нового телефона.
 *
 * @property qr строка QR для старого телефона; `null` — ещё не готова.
 * @property stage этап переноса.
 * @property failure отказ; `null` — перенос идёт или уже закончен.
 * @property historyImported переписка разобрана на этом телефоне (итог `TransferReceived`).
 * @property done учётная запись и переписка на этом телефоне.
 */
@Immutable
public data class TransferReceiveUiState(
    val qr: String? = null,
    val stage: TransferStage = TransferStage.WAITING_SCAN,
    val failure: TransferFailure? = null,
    val historyImported: Boolean = false,
    val done: Boolean = false,
)
