/*
 * DeleteDto.kt
 * Inly Android · Services · Сервер Inly · DTO
 *
 * Что делает: описывает ответ `POST /v1/delete` — «Удалить мои данные».
 * Зачем: заглушка подтверждает удаление тем же полем, что боевой сервер.
 * Связи: StubBackendTransport, фикстура `delete.response`.
 */

package chat.inly.messenger.services.backend.dto

import kotlinx.serialization.Serializable

/**
 * Ответ удаления.
 *
 * @property deleted данные удалены.
 */
@Serializable
internal data class DeleteDto(val deleted: Boolean = false)
