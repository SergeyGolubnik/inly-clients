/*
 * RecoveryDto.kt
 * Inly Android · Services · Резервная фраза
 *
 * Что делает: тела запросов и ответа резервной фразы — `PUT /v1/account/recovery`, `POST /v1/auth/recover`.
 * Зачем: имена полей — байт в байт как в protocol/openapi.yaml.
 * Связи: шлёт и разбирает HttpRecoveryService.
 */

package chat.inly.messenger.services.recovery

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Включить или заменить фразу.
 *
 * @property recoveryId поиск фразы.
 * @property verifier хэш секрета.
 */
@Serializable
internal data class RecoverySetRequest(
    @SerialName("recovery_id") val recoveryId: String,
    val verifier: String,
)

/**
 * Восстановление учётной записи.
 *
 * @property recoveryId поиск фразы.
 * @property recoveryAuth секрет фразы.
 * @property publicKey новый ключ устройства, SPKI DER, base64url.
 * @property challenge challenge сервера.
 * @property signature подпись `inly-recover-v1\n<challenge>\n<public_key>\n<recovery_id>` новым ключом.
 * @property platform платформа телефона.
 */
@Serializable
internal data class AuthRecoverRequest(
    @SerialName("recovery_id") val recoveryId: String,
    @SerialName("recovery_auth") val recoveryAuth: String,
    @SerialName("public_key") val publicKey: String,
    val challenge: String,
    val signature: String,
    val platform: String,
)

/**
 * Ответ восстановления (как у регистрации).
 *
 * @property deviceId id телефона учётной записи — прежний.
 * @property token токен доступа на 24 ч.
 */
@Serializable
internal data class AuthRecoverResponse(
    @SerialName("device_id") val deviceId: String,
    val token: String,
)
