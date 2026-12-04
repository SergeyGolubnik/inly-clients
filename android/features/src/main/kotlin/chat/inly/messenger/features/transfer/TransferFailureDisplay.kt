/*
 * TransferFailureDisplay.kt
 * Inly Android · Перенос на новый телефон · Представление отказов
 *
 * Что делает: превращает отказ ядра переноса в понятие экрана («код устарел», «нет связи», «прочее»), в текст и в
 * подпись этапа: старый телефон узнаёт «это не код переноса», «код устарел», «уже вошёл в другую учётную запись» и
 * «только с телефона».
 * Зачем: ViewModel отдаёт UiText, строки выбираются здесь (conventions.md §2), а не в модели (C-0065, ADR-070).
 * Связи: читают TransferReceiveViewModel и TransferSendViewModel; строки — `transfer_*`.
 */

package chat.inly.messenger.features.transfer

import chat.inly.messenger.core.R
import chat.inly.messenger.core.l10n.UiText
import chat.inly.messenger.services.backend.BackendError
import chat.inly.messenger.services.backend.BackendErrorCode
import chat.inly.messenger.services.transfer.TransferStage

/** Какой отказ получил новый телефон. */
internal fun BackendError.receiveFailure(): TransferFailure = when (this) {
    is BackendError.Http -> if (status == HTTP_TIMEOUT || code == BackendErrorCode.TRANSFER_INVALID) {
        TransferFailure.EXPIRED
    } else {
        TransferFailure.OTHER
    }
    BackendError.Network -> TransferFailure.NETWORK
    BackendError.Malformed -> TransferFailure.OTHER
}

/** Текст отказа нового телефона. */
internal fun TransferFailure.text(): UiText = when (this) {
    TransferFailure.EXPIRED -> UiText.Res(R.string.transfer_expired)
    TransferFailure.NETWORK -> UiText.Res(R.string.transfer_network)
    TransferFailure.OTHER -> UiText.Res(R.string.transfer_failed)
}

/** Текст отказа старого телефона: у каждого кода сервера свой. */
internal fun BackendError.sendFailure(): UiText = when (this) {
    BackendError.Network -> UiText.Res(R.string.transfer_network)
    BackendError.Malformed -> UiText.Res(R.string.transfer_wrongQr)
    is BackendError.Http -> when (code) {
        BackendErrorCode.TRANSFER_EXPIRED, BackendErrorCode.TRANSFER_INVALID ->
            UiText.Res(R.string.transfer_send_expired)
        BackendErrorCode.KEY_IN_USE -> UiText.Res(R.string.transfer_keyInUse)
        BackendErrorCode.PHONE_ONLY -> UiText.Res(R.string.transfer_phoneOnly)
        else -> UiText.Res(R.string.transfer_failed)
    }
}

/** Подпись этапа переноса; `null` — своя подпись у этого этапа не нужна. */
internal fun TransferStage.stageText(): UiText? = when (this) {
    TransferStage.SENDING -> UiText.Res(R.string.transfer_stage_sending)
    TransferStage.HANDOVER -> UiText.Res(R.string.transfer_stage_handover)
    TransferStage.IMPORTING -> UiText.Res(R.string.transfer_stage_importing)
    TransferStage.WAITING_SCAN, TransferStage.DONE -> null
}

/** HTTP-статус «истёк срок ожидания QR». */
private const val HTTP_TIMEOUT = 408
