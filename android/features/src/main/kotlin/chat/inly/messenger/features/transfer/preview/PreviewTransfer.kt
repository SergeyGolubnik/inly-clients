/*
 * PreviewTransfer.kt
 * Inly Android · Перенос на новый телефон · Превью · Ядро в памяти
 *
 * Что делает: перенос в памяти для превью экранов: новый телефон «показывает» QR и остаётся в ожидании скана, старый
 * телефон всегда передаёт учётную запись.
 * Зачем: превью не ходят на сервер и не включают камеру, а в :features нельзя брать фейки тестов (R6).
 * Связи: подставляется в превью TransferReceiveScreen вместо HttpTransferService; состояния — TransferPreviewData.
 */

package chat.inly.messenger.features.transfer.preview

import chat.inly.messenger.services.backend.BackendResult
import chat.inly.messenger.services.transfer.TransferReceived
import chat.inly.messenger.services.transfer.TransferService
import chat.inly.messenger.services.transfer.TransferStage
import kotlinx.coroutines.awaitCancellation

/** QR переноса для превью: дальше он не разбирается. */
internal const val PREVIEW_TRANSFER_QR = "inly://transfer?v=1&k=preview-key&n=preview-nonce&e=preview-agreement"

/**
 * Перенос в памяти для превью.
 *
 * @property qr строка QR, которую «показал» новый телефон.
 */
internal class PreviewTransfer(private val qr: String = PREVIEW_TRANSFER_QR) : TransferService {
    /** Ждёт старого телефона, ничего не делая: превью показывает ожидание QR. */
    override suspend fun receive(
        onQr: (String) -> Unit,
        onStage: (TransferStage) -> Unit,
    ): BackendResult<TransferReceived> {
        onQr(qr)
        onStage(TransferStage.WAITING_SCAN)
        awaitCancellation()
    }

    /** Старый телефон в превью всегда переносит успешно. */
    override suspend fun send(qr: String, onStage: (TransferStage) -> Unit): BackendResult<Unit> {
        onStage(TransferStage.DONE)
        return BackendResult.Success(Unit)
    }
}
