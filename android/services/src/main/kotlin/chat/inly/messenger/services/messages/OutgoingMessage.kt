/*
 * OutgoingMessage.kt
 * Inly Android · Services · Сообщения
 *
 * Что делает: своё сообщение в виде, в котором оно уходит на сервер: ключ идемпотентности, контакт, текст или
 * подпись, язык, ответ, «переслано» и id загруженного вложения.
 * Зачем: повтор отправки тем же `client_id` сервер не дублирует, поэтому «не отправлено» можно повторять.
 * Связи: собирает BackendMessagesService из ChatMessage; отправляет MessagesBackend.send.
 */

package chat.inly.messenger.services.messages

import chat.inly.messenger.models.messages.ChatMention
import chat.inly.messenger.models.messages.ChatPoll
import chat.inly.messenger.models.messages.ChatSticker
import chat.inly.messenger.models.messages.LinkPreview
import chat.inly.messenger.services.backend.dto.EnvelopeOutDto

/**
 * Отправляемое сообщение.
 *
 * @property clientId ключ идемпотентности.
 * @property contactId контакт.
 * @property text текст или подпись вложения (может быть пустой у вложения).
 * @property language язык оригинала.
 * @property replyTo id сообщения, на которое ответ.
 * @property forwarded переслано.
 * @property attachmentId id вложения на сервере.
 * @property mentions группа (C-0052): упоминания — в шифрованное содержимое (`m`).
 * @property mentionIds группа: открытый список `mentions` запроса — упомянутые и автор `reply_to` (ADR-072).
 * @property disappearS срок исчезающего (`dt`, C-0068) — таймер чата в момент написания; `null` — не исчезает.
 * @property disappearSet сервисное `svc: "dt"` личного чата: новый таймер (`0` — выключить); `null` — обычное.
 * @property deliverAt отложенное (C-0069, ADR-076): открытое время доставки, секунды Unix; `null` — сразу.
 * @property poll новый опрос группы (C-0070, ADR-077).
 * @property pollId голос или закрытие опроса с этим id: сервисное, без строки в ленте, `silent`.
 * @property choices голос: номера вариантов (пусто — отозвать); `null` при [pollId] — закрытие.
 * @property sticker стикер (C-0072, ADR-079): в содержимое `st`, [text] — его эмодзи.
 * @property only адресное тихое (C-0071, ключ кадров звонка): member_id получателей; `null` — вся группа.
 * @property shop тихое изменение списка покупок группы (C-0112).
 * @property arrival локальный признак быстрой фразы, запрещает отправку без шифрования при повторе.
 */
internal data class OutgoingMessage(
    val clientId: String,
    val contactId: String,
    val text: String,
    val language: String?,
    val replyTo: String?,
    val forwarded: Boolean,
    val attachmentId: String?,
    val envelopes: List<EnvelopeOutDto>? = null,
    val mentions: List<ChatMention> = emptyList(),
    val mentionIds: List<String> = emptyList(),
    val linkPreview: LinkPreview? = null,
    val videoNote: Boolean = false,
    val disappearS: Int? = null,
    val disappearSet: Int? = null,
    val deliverAt: Long? = null,
    val poll: ChatPoll? = null,
    val pollId: String? = null,
    val choices: List<Int>? = null,
    val only: List<String>? = null,
    val sticker: ChatSticker? = null,
    val shop: chat.inly.messenger.models.messages.ShoppingChange? = null,
    val arrival: Boolean = false,
) {
    /** Тихое сервисное (голос, закрытие, ключ звонка): сервер шлёт sync без пуша. */
    val silent: Boolean get() = pollId != null || only != null || shop != null
}
