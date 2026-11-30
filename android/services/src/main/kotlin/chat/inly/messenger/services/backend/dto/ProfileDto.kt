/*
 * ProfileDto.kt
 * Inly Android · Services · Сервер Inly · DTO
 *
 * Что делает: описывает фото профиля — `GET /v1/profile`, `PUT /v1/profile/avatar`, `DELETE /v1/profile/avatar`.
 * Зачем: имена полей — байт в байт как в контракте (GlassesVoice `backend/API.md`, «Фото профиля»).
 * Связи: разбирает HttpCommunicationBackend; отвечает StubCommunicationBackend.
 */

package chat.inly.messenger.services.backend.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Версия своего фото в ответе сервера.
 *
 * @property avatarVersion версия; `null` — фото нет.
 */
@Serializable
internal data class AvatarVersionResponse(@SerialName("avatar_version") val avatarVersion: Int? = null)

/**
 * Тело `PUT /v1/profile/avatar`.
 *
 * @property image JPEG в base64 без переносов.
 */
@Serializable
internal data class AvatarUploadRequest(val image: String)
