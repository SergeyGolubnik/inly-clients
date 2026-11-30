/*
 * BackendResponse.kt
 * Inly Android · Services · Сервер Inly
 *
 * Что делает: описывает ответ сервера Inly без привязки к библиотеке: статус и тело.
 * Зачем: разбор статуса и JSON — дело клиента, а не транспорта; заглушка и фейк отвечают теми же данными.
 * Связи: возвращает BackendTransport; разбирает HttpBackendClient.
 */

package chat.inly.messenger.services.backend

/**
 * HTTP-ответ сервера.
 *
 * @property status HTTP-статус.
 * @property body тело ответа текстом (JSON).
 */
internal data class BackendResponse(val status: Int, val body: String)
