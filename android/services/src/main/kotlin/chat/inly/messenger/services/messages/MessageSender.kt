/*
 * MessageSender.kt
 * Inly Android · Services · Сообщения
 *
 * Что делает: отправка своих сообщений: текст, вложение с подписью, повтор «не отправлено».
 * Зачем: сообщение сразу попадает в ленту как «отправляется», потом получает id сервера или «не отправлено»; повтор
 * тем же `client_id` сервер не дублирует.
 * Связи: реализует MessageSending; входит в MessagesService.
 */

package chat.inly.messenger.services.messages

import chat.inly.messenger.models.messages.ChatAttachment
import chat.inly.messenger.models.messages.ChatMention

/** Отправка сообщений. Результат `null` — принято сервером, иначе причина (сообщение остаётся «не отправлено»). */
public interface MessageSender {
    /**
     * Отправляет [text] контакту [contactId]; [replyTo] — ответ на сообщение, [forwarded] — «переслано»;
     * [mentions] — упоминания участников группы в [text] (C-0052; смещения — в неурезанном [text]).
     */
    public suspend fun send(
        text: String,
        contactId: String,
        replyTo: String? = null,
        forwarded: Boolean = false,
        mentions: List<ChatMention> = emptyList(),
    ): MessageFailure?

    /** Отправляет вложение (файл уже в папке вложений) с подписью [caption] (может быть пустой). */
    public suspend fun sendAttachment(
        attachment: ChatAttachment,
        caption: String,
        contactId: String,
        replyTo: String? = null,
        forwarded: Boolean = false,
    ): MessageFailure?

    /** Повторяет отправку «не отправлено» тем же `client_id`. */
    public suspend fun retry(messageId: String, contactId: String): MessageFailure?
}
