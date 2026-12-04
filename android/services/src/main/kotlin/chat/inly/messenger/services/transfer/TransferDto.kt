/*
 * TransferDto.kt
 * Inly Android · Services · Перенос на новый телефон
 *
 * Что делает: тела запросов и ответов переноса по QR (protocol/openapi.yaml: AccountTransferRequest,
 * AccountTransferCreated, AccountTransferState, AuthTransferClaimRequest).
 * Связи: HttpTransferService.
 */

package chat.inly.messenger.services.transfer

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
internal data class AccountTransferRequest(
    @SerialName("public_key") val publicKey: String,
    val nonce: String,
)

@Serializable
internal data class AccountTransferCreated(
    @SerialName("transfer_id") val transferId: String,
    @SerialName("expires_at") val expiresAt: Long = 0,
)

@Serializable
internal data class AccountTransferState(val state: String)

@Serializable
internal data class AuthTransferClaimRequest(
    val nonce: String,
    @SerialName("public_key") val publicKey: String,
    val challenge: String,
    val signature: String,
    val platform: String,
)

@Serializable
internal data class AuthTransferClaimed(
    @SerialName("device_id") val deviceId: String,
    val token: String,
)
