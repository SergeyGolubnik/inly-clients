/*
 * SentMessage.kt
 * Inly Android · Services · Сообщения
 *
 * Что делает: ответ сервера на отправку — id сообщения, курсор ленты и язык получателя.
 * Зачем: до ответа своё сообщение живёт под `client_id`; после — под id сервера.
 * Связи: возвращает MessagesBackend.send; читает BackendMessagesService.
 */

package chat.inly.messenger.services.messages

/**
 * Принятое сервером сообщение.
 *
 * @property id id сообщения на сервере.
 * @property seq курсор ленты.
 * @property targetLanguage язык получателя.
 * @property createdAt время сервера (у отложенного — время постановки, станет временем доставки).
 * @property deliverAt отложенное (C-0069): когда сервер его отправит; `null` — отправлено сразу.
 */
internal data class SentMessage(
    val id: String,
    val seq: Long?,
    val targetLanguage: String?,
    val createdAt: Long? = null,
    val deliverAt: Long? = null,
)
