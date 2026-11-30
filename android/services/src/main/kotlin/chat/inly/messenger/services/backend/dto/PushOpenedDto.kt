/*
 * PushOpenedDto.kt
 * Inly Android · Services · Сервер · DTO
 *
 * Что делает: описывает запрос и ответ `POST /v1/push/opened` — касание пуша по идентификатору отправки.
 * Зачем: сервер считает открытия по кампаниям (доля открытий в `push.mjs stats`); засчитывается один раз и только
 * устройству, которому пуш отправлен (контракт — GlassesVoice `backend/API.md`, пример `push.opened.request`).
 * Связи: HttpBackendClient (PushBackend), BackendPushTaps; тест — PushDtoTest.
 */

package chat.inly.messenger.services.backend.dto

import kotlinx.serialization.Serializable

/**
 * Касание пуша.
 *
 * @property send идентификатор отправки (UUID из пуша).
 */
@Serializable
internal data class PushOpenedRequest(val send: String)

/**
 * Ответ на касание.
 *
 * @property counted открытие засчитано этим запросом.
 */
@Serializable
internal data class PushOpenedResponse(val counted: Boolean = false)
