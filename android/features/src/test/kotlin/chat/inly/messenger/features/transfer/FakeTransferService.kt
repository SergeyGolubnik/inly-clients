/*
 * FakeTransferService.kt
 * Inly Android · Тесты · Перенос на новый телефон
 *
 * Что делает: перенос в памяти: заданные итоги приёма и отправки, отданный QR, пройденные этапы и счёт обращений.
 * Зачем: экраны переноса проверяются без сервера, ключей и сети (C-0065).
 * Связи: подменяет TransferService в TransferReceiveViewModelTest и TransferSendViewModelTest. Аналог — фейки
 * :services в testFixtures.
 */

package chat.inly.messenger.features.transfer

import chat.inly.messenger.services.backend.BackendResult
import chat.inly.messenger.services.transfer.TransferReceived
import chat.inly.messenger.services.transfer.TransferService
import chat.inly.messenger.services.transfer.TransferStage

/** QR переноса для тестов: формат тот же, что у `TransferQr`. */
internal const val TEST_TRANSFER_QR = "inly://transfer?v=1&k=key&n=nonce&e=agreement"

/**
 * Перенос в памяти.
 *
 * @property receiveResult итог приёма; по умолчанию — учётная запись и переписка на месте.
 * @property sendResult итог отправки; по умолчанию — учётная запись передана.
 * @property qr строка QR, которую «показывает» новый телефон.
 * @property stages этапы, которые ядро сообщает по ходу переноса.
 */
internal class FakeTransferService(
    private val receiveResult: BackendResult<TransferReceived> =
        BackendResult.Success(TransferReceived(historyImported = true)),
    private val sendResult: BackendResult<Unit> = BackendResult.Success(Unit),
    private val qr: String = TEST_TRANSFER_QR,
    private val stages: List<TransferStage> = listOf(TransferStage.SENDING),
) : TransferService {
    /** Сколько раз звали приём. */
    var receiveCalls: Int = 0
        private set

    /** Сколько раз звали отправку. */
    var sendCalls: Int = 0
        private set

    /** Строка QR, с которой звали отправку. */
    var sentQr: String? = null
        private set

    /** Отдаёт QR, сообщает этапы и возвращает заданный итог. */
    override suspend fun receive(
        onQr: (String) -> Unit,
        onStage: (TransferStage) -> Unit,
    ): BackendResult<TransferReceived> {
        receiveCalls += 1
        onQr(qr)
        stages.forEach(onStage)
        return receiveResult
    }

    /** Запоминает строку QR, сообщает этапы и возвращает заданный итог. */
    override suspend fun send(qr: String, onStage: (TransferStage) -> Unit): BackendResult<Unit> {
        sendCalls += 1
        sentQr = qr
        stages.forEach(onStage)
        return sendResult
    }
}
