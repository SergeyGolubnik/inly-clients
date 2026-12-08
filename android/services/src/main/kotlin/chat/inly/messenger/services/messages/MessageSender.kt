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
import chat.inly.messenger.models.messages.LinkPreview

/** Отправка сообщений. Результат `null` — принято сервером, иначе причина (сообщение остаётся «не отправлено»). */
public interface MessageSender {
    /**
     * Отправляет [text] контакту [contactId]; [replyTo] — ответ на сообщение, [forwarded] — «переслано»;
     * [mentions] — упоминания участников группы в [text] (C-0052; смещения — в неурезанном [text]);
     * [linkPreview] — превью первой ссылки без картинки (C-0053).
     */
    public suspend fun send(
        text: String,
        contactId: String,
        replyTo: String? = null,
        forwarded: Boolean = false,
        mentions: List<ChatMention> = emptyList(),
        linkPreview: LinkPreview? = null,
    ): MessageFailure?

    /**
     * Отправляет вложение (файл уже в папке вложений) с подписью [caption] (может быть пустой); [linkPreview] с
     * `image` — вложение и есть картинка превью ссылки из подписи (C-0053, ADR-073).
     */
    public suspend fun sendAttachment(
        attachment: ChatAttachment,
        caption: String,
        contactId: String,
        replyTo: String? = null,
        forwarded: Boolean = false,
        linkPreview: LinkPreview? = null,
    ): MessageFailure?

    /** Повторяет отправку «не отправлено» тем же `client_id`. */
    public suspend fun retry(messageId: String, contactId: String): MessageFailure?

    /** Таймер исчезающих чата [contactId] сейчас, секунды; `0` — выключен (C-0068, ADR-075). */
    public fun disappearTimer(contactId: String): Int = 0

    /**
     * Меняет таймер исчезающих личного чата [contactId] сервисным сообщением `svc: "dt"` ([seconds] = `0` — выключить);
     * строка появляется в ленте сразу. Таймер группы меняет GroupsService.setDisappear.
     */
    public suspend fun setDisappearTimer(contactId: String, seconds: Int): MessageFailure? = null
}
