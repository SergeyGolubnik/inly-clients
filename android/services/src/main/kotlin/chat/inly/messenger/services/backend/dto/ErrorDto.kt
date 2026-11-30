/*
 * ErrorDto.kt
 * Inly Android · Services · Сервер Inly · DTO
 *
 * Что делает: описывает тело отказа сервера — `{ code, error }`, иногда с кошельком.
 * Зачем: по `code` приложение выбирает свой текст; форму проверяют тесты по фикстурам `error.unauthorized` и
 * `error.balance_empty` (GlassesVoice `backend/API.md`).
 * Связи: разбирает HttpBackendClient в BackendError.Http; отвечает StubBackendTransport.
 */

package chat.inly.messenger.services.backend.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Тело отказа.
 *
 * @property code машиночитаемый код отказа.
 * @property error русский текст для старых сборок и журнала.
 * @property retryAfterSeconds через сколько секунд повторить (`retry_after_s`: звонки, лимиты).
 */
@Serializable
internal data class ErrorDto(
    val code: String? = null,
    val error: String? = null,
    @SerialName("retry_after_s") val retryAfterSeconds: Int? = null,
)
