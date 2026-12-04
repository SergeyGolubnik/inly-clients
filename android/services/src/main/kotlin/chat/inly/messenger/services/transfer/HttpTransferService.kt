/*
 * HttpTransferService.kt
 * Inly Android · Services · Перенос на новый телефон
 *
 * Что делает: перенос по QR поверх сервера Inly (C-0065, ADR-070, protocol/history-transfer.md § А). Новый телефон:
 * новый ключ устройства под замком входа, QR с ключом, nonce и одноразовым ключом шифрования, опрос
 * `GET /v1/auth/transfer/{nonce}`, claim (подпись `inly-transfer-v1`), пакет `kind: transfer`. Старый: заявка,
 * пакет переписки (ECIES на ключ из QR), commit.
 * Зачем: смена телефона без фразы и без потери переписки; сервер видит только шифротекст (ADR-014).
 * Связи: DeviceIdentity.recover (тот же замок и смена ключа, что у фразы), HistoryTransferService, LabelsCipher.
 * Аналог на iOS — TransferService.swift.
 */

package chat.inly.messenger.services.transfer

import chat.inly.messenger.core.logging.AppLog
import chat.inly.messenger.services.backend.AuthorizedGateway
import chat.inly.messenger.services.backend.BackendEndpoint
import chat.inly.messenger.services.backend.BackendError
import chat.inly.messenger.services.backend.BackendResult
import chat.inly.messenger.services.backend.DeviceIdentity
import chat.inly.messenger.services.backend.dto.AuthChallengeResponse
import chat.inly.messenger.services.backend.dto.BackendJson
import chat.inly.messenger.services.backend.map
import chat.inly.messenger.services.communication.call
import chat.inly.messenger.services.devices.HistoryTransferService
import kotlinx.coroutines.delay
import kotlinx.serialization.DeserializationStrategy
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.SecureRandom
import java.security.spec.ECGenParameterSpec
import java.util.Base64

/**
 * Перенос по QR.
 *
 * @property gateway запросы с токеном устройства.
 * @property anonymousPost `POST` без токена (challenge, claim).
 * @property anonymousGet `GET` без токена (опрос состояния).
 * @property identity ключ, id и токен устройства.
 * @property history пакет переписки.
 * @property afterReceive учётная запись на этом телефоне: ключи E2E, лента, пуши.
 * @property afterSend учётная запись ушла на новый телефон: остановить копию в облаке (тот же device_id у нового).
 * @property pause ожидание между опросами (тесты — без реального времени).
 * @property clock текущее время, мс (срок QR).
 * @property platform платформа в claim.
 */
internal class HttpTransferService(
    private val gateway: AuthorizedGateway,
    private val anonymousPost: suspend (String, String) -> BackendResult<String>,
    private val anonymousGet: suspend (String) -> BackendResult<String>,
    private val identity: DeviceIdentity,
    private val history: HistoryTransferService,
    private val afterReceive: suspend () -> Unit = {},
    private val afterSend: suspend () -> Unit = {},
    private val pause: suspend (Long) -> Unit = { delay(it) },
    private val clock: () -> Long = System::currentTimeMillis,
    private val platform: String = BackendEndpoint.PLATFORM,
) : TransferService {

    // ---- новый телефон ----

    override suspend fun receive(
        onQr: (String) -> Unit,
        onStage: (TransferStage) -> Unit,
    ): BackendResult<TransferReceived> {
        val nonce = b64(ByteArray(NONCE_BYTES).also(random::nextBytes))
        val agreement = agreementPair()
        // Прежние id и токен забываются, ключ — новый; известную телефону учётную запись не удаляем (ERR-0087).
        val claimed = identity.recover {
            val publicKey = identity.publicKey()
            onQr(TransferQr(publicKey, nonce, b64(agreement.public.encoded)).uri())
            onStage(TransferStage.WAITING_SCAN)
            when (val waited = waitCommitted(nonce, onStage)) {
                is BackendResult.Failure -> waited
                is BackendResult.Success -> {
                    onStage(TransferStage.HANDOVER)
                    claim(nonce, publicKey)
                }
            }
        }
        if (claimed is BackendResult.Failure) {
            AppLog.note("перенос: не получен (${claimed.error})")
            return claimed
        }
        AppLog.note("перенос: учётная запись на этом телефоне")
        afterReceive()
        onStage(TransferStage.IMPORTING)
        val ready = history.pendingTransfer().firstOrNull()
        val imported = ready != null && history.receive(ready, agreement.private)
        if (!imported) AppLog.note("перенос: переписка не импортирована")
        onStage(TransferStage.DONE)
        return BackendResult.Success(TransferReceived(historyImported = imported))
    }

    /** Опрос раз в [POLL_MS], пока старый телефон не передаст учётную запись; срок — [QR_MS] без сканирования. */
    private suspend fun waitCommitted(nonce: String, onStage: (TransferStage) -> Unit): BackendResult<Unit> {
        // Начало ожидания (срок QR), отсканирован ли уже, сбоев сети подряд.
        val started = clock()
        var scanned = false
        var networkFailures = 0
        var outcome: BackendResult<Unit>? = null
        while (outcome == null) {
            // Ответ опроса: состояние или отказ.
            val reply = anonymousGet("${BackendEndpoint.AUTH_TRANSFER}/$nonce")
            networkFailures = if (reply.isNetworkFailure()) networkFailures + 1 else 0
            val state = (reply as? BackendResult.Success)
                ?.let { decode(AccountTransferState.serializer(), it.value)?.state }
            // Старый мог успеть всё между опросами — этап «отправляет» экран видит всё равно.
            if (!scanned && (state == STATE_PENDING || state == STATE_COMMITTED)) {
                scanned = true
                onStage(TransferStage.SENDING)
            }
            outcome = verdict(reply, state, networkFailures, expired = clock() - started > QR_MS)
            if (outcome == null) pause(POLL_MS)
        }
        return outcome
    }

    /** Итог одного опроса: `null` — ждать дальше. */
    private fun verdict(
        reply: BackendResult<String>,
        state: String?,
        networkFailures: Int,
        expired: Boolean,
    ): BackendResult<Unit>? = when {
        state == STATE_COMMITTED -> BackendResult.Success(Unit)
        reply is BackendResult.Failure -> if (networkFailures in 1..MAX_NETWORK_FAILURES) null else reply
        state == STATE_WAITING -> if (expired) BackendResult.Failure(QR_TIMEOUT) else null
        state == STATE_PENDING -> null
        else -> BackendResult.Failure(BackendError.Malformed)
    }

    /** Сбой сети (не отказ сервера) — опрос продолжается. */
    private fun BackendResult<String>.isNetworkFailure(): Boolean =
        this is BackendResult.Failure && error is BackendError.Network

    /** challenge → подпись ключом устройства → claim; итог — (id телефона, токен). */
    private suspend fun claim(nonce: String, publicKey: String): BackendResult<Pair<String, String>> {
        val challenge = when (val c = anonymousPost(BackendEndpoint.AUTH_CHALLENGE, "{}")) {
            is BackendResult.Failure -> return c
            is BackendResult.Success -> decode(AuthChallengeResponse.serializer(), c.value)?.challenge
                ?: return BackendResult.Failure(BackendError.Malformed)
        }
        val request = AuthTransferClaimRequest(
            nonce = nonce,
            publicKey = publicKey,
            challenge = challenge,
            signature = identity.signText("inly-transfer-v1\n$challenge\n$publicKey\n$nonce"),
            platform = platform,
        )
        val body = BackendJson.format.encodeToString(AuthTransferClaimRequest.serializer(), request)
        return when (val sent = anonymousPost(BackendEndpoint.AUTH_TRANSFER_CLAIM, body)) {
            is BackendResult.Failure -> sent
            is BackendResult.Success -> decode(AuthTransferClaimed.serializer(), sent.value)
                ?.let { BackendResult.Success(it.deviceId to it.token) }
                ?: BackendResult.Failure(BackendError.Malformed)
        }
    }

    // ---- старый телефон ----

    override suspend fun send(qr: String, onStage: (TransferStage) -> Unit): BackendResult<Unit> {
        val parsed = TransferQr.parse(qr) ?: return BackendResult.Failure(BackendError.Malformed)
        val ownId = identity.deviceId()?.value ?: return BackendResult.Failure(BackendError.Malformed)
        onStage(TransferStage.SENDING)
        val body = BackendJson.format.encodeToString(
            AccountTransferRequest.serializer(),
            AccountTransferRequest(parsed.publicKey, parsed.nonce),
        )
        val created = gateway.call(POST, BackendEndpoint.ACCOUNT_TRANSFER, body, AccountTransferCreated.serializer())
        val id = when (created) {
            is BackendResult.Failure -> return created
            is BackendResult.Success -> created.value.transferId
        }
        if (!history.sendTransfer(ownId, parsed.agreementKey)) {
            gateway.send(DELETE, "${BackendEndpoint.ACCOUNT_TRANSFER}/$id", null, binary = false)
            return BackendResult.Failure(BackendError.Network)
        }
        onStage(TransferStage.HANDOVER)
        val committed = gateway.send(POST, "${BackendEndpoint.ACCOUNT_TRANSFER}/$id/commit", null, binary = false)
        if (committed is BackendResult.Success) {
            AppLog.note("перенос: учётная запись передана новому телефону")
            afterSend()
            onStage(TransferStage.DONE)
        }
        return committed.map { }
    }

    /** Одноразовая пара P-256 для ключа пакета (Keystore-ключ устройства — только подпись). */
    private fun agreementPair(): KeyPair = KeyPairGenerator.getInstance("EC").run {
        initialize(ECGenParameterSpec("secp256r1"))
        generateKeyPair()
    }

    /** JSON → [strategy]; ошибка разбора — `null`. */
    private fun <T> decode(strategy: DeserializationStrategy<T>, text: String): T? =
        runCatching { BackendJson.format.decodeFromString(strategy, text) }.getOrNull()

    private fun b64(bytes: ByteArray): String = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)

    private companion object {
        const val POST = "POST"
        const val DELETE = "DELETE"
        const val NONCE_BYTES = 16
        const val POLL_MS = 2_000L
        const val QR_MS = 10 * 60_000L
        const val MAX_NETWORK_FAILURES = 30
        const val STATE_WAITING = "waiting"
        const val STATE_PENDING = "pending"
        const val STATE_COMMITTED = "committed"

        /** Срок QR вышел без сканирования — показать новый. */
        val QR_TIMEOUT = BackendError.Http(408, null, "QR устарел")
        val random = SecureRandom()
    }
}
