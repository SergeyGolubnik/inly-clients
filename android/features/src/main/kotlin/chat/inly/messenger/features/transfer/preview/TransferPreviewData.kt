/*
 * TransferPreviewData.kt
 * Inly Android · Перенос на новый телефон · Превью · Состояния экранов
 *
 * Что делает: состояния обоих экранов переноса для превью: ожидание QR, «Переносим…», «Готово», «Перенесено» и отказы.
 * Зачем: превью показывают каждый шаг без сервера, камеры и диска; в :features нельзя брать фейки тестов (R6).
 * Связи: читают превью TransferReceiveScreen и TransferSendScreen.
 */

package chat.inly.messenger.features.transfer.preview

import chat.inly.messenger.core.R
import chat.inly.messenger.core.l10n.UiText
import chat.inly.messenger.features.transfer.TransferFailure
import chat.inly.messenger.features.transfer.TransferReceiveUiState
import chat.inly.messenger.features.transfer.TransferSendStep
import chat.inly.messenger.features.transfer.TransferSendUiState
import chat.inly.messenger.services.transfer.TransferStage

/** Состояния экранов переноса для превью. */
internal object TransferPreviewData {
    /** Новый телефон: QR показан, старый ещё не сканировал. */
    val waiting: TransferReceiveUiState = TransferReceiveUiState(qr = PREVIEW_TRANSFER_QR)

    /** Новый телефон: сохраняет переписку. */
    val importing: TransferReceiveUiState = TransferReceiveUiState(stage = TransferStage.IMPORTING)

    /** Новый телефон: учётная запись и переписка на месте. */
    val done: TransferReceiveUiState = TransferReceiveUiState(
        stage = TransferStage.DONE,
        done = true,
        historyImported = true,
    )

    /** Новый телефон: код устарел. */
    val expired: TransferReceiveUiState = TransferReceiveUiState(failure = TransferFailure.EXPIRED)

    /** Старый телефон: объяснение и «Сканировать код». */
    val sendIntro: TransferSendUiState = TransferSendUiState()

    /** Старый телефон: отправляет переписку. */
    val sendSending: TransferSendUiState = TransferSendUiState(
        step = TransferSendStep.SENDING,
        stage = TransferStage.SENDING,
    )

    /** Старый телефон: учётная запись уже на новом телефоне. */
    val sendDone: TransferSendUiState = TransferSendUiState(step = TransferSendStep.DONE, stage = TransferStage.DONE)

    /** Старый телефон: QR устарел. */
    val sendExpired: TransferSendUiState = TransferSendUiState(
        failure = UiText.Res(R.string.transfer_send_expired),
    )
}
