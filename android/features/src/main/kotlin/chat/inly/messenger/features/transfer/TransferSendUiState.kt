/*
 * TransferSendUiState.kt
 * Inly Android · Перенос на новый телефон · Состояние старого телефона
 *
 * Что делает: описывает экран «Перенос на новый телефон» на старом телефоне: шаг (объяснение, вопрос, перенос, итог),
 * открытый сканер, прочитанный QR, этап переноса, отказ и стирание данных.
 * Зачем: экран рисует состояние и ничего не решает сам (MVVM, .tech/conventions.md §2); C-0065, ADR-070.
 * Связи: создаёт TransferSendViewModel; рисует TransferSendScreen. Аналог на iOS — TransferSendUiState.swift.
 */

package chat.inly.messenger.features.transfer

import androidx.compose.runtime.Immutable
import chat.inly.messenger.core.l10n.UiText
import chat.inly.messenger.services.transfer.TransferStage

/**
 * Состояние старого телефона.
 *
 * @property step текущий шаг.
 * @property scanning открыт сканер QR.
 * @property scanned прочитанный QR переноса, ждёт подтверждения; `null` — ещё не читали.
 * @property stage этап переноса.
 * @property failure отказ словами; `null` — отказа нет.
 * @property erasing данные стираются на этом телефоне.
 * @property erased данные на этом телефоне стёрты (как «Данные удалены» в Настройках).
 */
@Immutable
public data class TransferSendUiState(
    val step: TransferSendStep = TransferSendStep.INTRO,
    val scanning: Boolean = false,
    val scanned: String? = null,
    val stage: TransferStage = TransferStage.SENDING,
    val failure: UiText? = null,
    val erasing: Boolean = false,
    val erased: Boolean = false,
)
