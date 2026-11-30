/*
 * DeleteDto.kt
 * Inly Android · Services · Сервер Inly · DTO
 *
 * Что делает: описывает ответ `POST /v1/delete` — «Удалить мои данные».
 * Зачем: сервер стирает устройство, начисления, сессии, журнал и профиль пушей; UUID и отпечаток остаются, чтобы
 * вернувшееся устройство не получило бесплатный старт снова (GlassesVoice `backend/API.md`).
 * Связи: читает HttpBackendClient; пример — фикстура `delete.response`.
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
