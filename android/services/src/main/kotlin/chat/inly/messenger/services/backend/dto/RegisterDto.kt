/*
 * RegisterDto.kt
 * Inly Android · Services · Сервер Inly · DTO
 *
 * Что делает: запросы и ответы входа по ключу устройства — `POST /v1/auth/challenge`, `/v1/auth/register`,
 * `/v1/auth/token` (C-0009, protocol/openapi.yaml).
 * Зачем: имена полей — байт в байт как в контракте.
 * Связи: отправляет и разбирает HttpBackendClient; отвечает StubBackendTransport.
 */

package chat.inly.messenger.services.backend.dto

import chat.inly.messenger.services.backend.BackendEndpoint
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Одноразовый challenge сервера.
 *
 * @property challenge 32 случайных байта, base64url.
 */
@Serializable
internal data class AuthChallengeResponse(val challenge: String)

/**
 * Регистрация по ключу.
 *
 * @property publicKey открытый ключ P-256, SPKI DER, base64url.
 * @property challenge challenge сервера.
 * @property signature подпись строки входа над открытым ключом.
 * @property platform платформа — всегда `android`.
 * @property inviteCode код из ссылки, по которой пришёл человек (необязателен).
 */
@Serializable
internal data class AuthRegisterRequest(
    @SerialName("public_key") val publicKey: String,
    val challenge: String,
    val signature: String,
    val platform: String = BackendEndpoint.PLATFORM,
    @SerialName("invite_code") val inviteCode: String? = null,
)

/**
 * Ответ регистрации.
 *
 * @property deviceId id устройства, выданный сервером.
 * @property token токен доступа на 24 ч.
 */
@Serializable
internal data class AuthRegisterResponse(
    @SerialName("device_id") val deviceId: String,
    val token: String,
)

/**
 * Новый токен по подписи.
 *
 * @property deviceId id устройства.
 * @property challenge challenge сервера.
 * @property signature подпись строки входа над id устройства.
 */
@Serializable
internal data class AuthTokenRequest(
    @SerialName("device_id") val deviceId: String,
    val challenge: String,
    val signature: String,
)

/**
 * Новый токен доступа.
 *
 * @property token токен доступа на 24 ч.
 */
@Serializable
internal data class AuthTokenResponse(val token: String)
