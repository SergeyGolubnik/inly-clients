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

import chat.inly.messenger.models.messages.ArrivalKind
import chat.inly.messenger.models.messages.ChatAttachment
import chat.inly.messenger.models.messages.ChatLocation
import chat.inly.messenger.models.messages.ChatMention
import chat.inly.messenger.models.messages.ChatSticker
import chat.inly.messenger.models.messages.LinkPreview
import chat.inly.messenger.models.messages.SosMark

/** Отправка сообщений. Результат `null` — принято сервером, иначе причина (сообщение остаётся «не отправлено»). */
@Suppress("TooManyFunctions") // по одному методу на действие отправителя, включая быстрый текст
public interface MessageSender {
    /** Отправляет фразу [text] вида [kind] о прибытии в [contactId] отдельно от черновика и только в конвертах. */
    public suspend fun sendArrival(
        text: String,
        contactId: String,
        kind: ArrivalKind = ArrivalKind.ARRIVED,
    ): MessageFailure? = MessageFailure.REJECTED

    /**
     * Геопозиция [location] в [contactId] (C-0118): только в конвертах; [text] — запасной вид без координат.
     * У трансляции `until` задан; дальше её ведёт LiveLocationService. [onQueued] получает `client_id`, как только
     * сообщение в истории.
     */
    public suspend fun sendLocation(
        text: String,
        contactId: String,
        location: ChatLocation,
        onQueued: (String) -> Unit = {},
    ): MessageFailure? = MessageFailure.REJECTED

    /**
     * SOS или отбой [mark] в личный чат [contactId] (C-0117): только в конвертах, [text] — запасной вид без времени.
     * [onQueued] получает `client_id`, как только сообщение в истории.
     */
    public suspend fun sendSos(
        text: String,
        contactId: String,
        mark: SosMark,
        onQueued: (String) -> Unit = {},
    ): MessageFailure? = MessageFailure.REJECTED

    /** Одно изменение общего списка покупок группы. */
    public suspend fun changeShopping(
        contactId: String,
        change: chat.inly.messenger.models.messages.ShoppingChange,
    ): MessageFailure? = null

    /**
     * Одно изменение альбома группы (C-0116). [photo] — только у копии для нового участника: её файл в папке вложений
     * принадлежит этой отправке.
     */
    public suspend fun changeAlbum(
        contactId: String,
        change: chat.inly.messenger.models.albums.AlbumChange,
        photo: ChatAttachment? = null,
    ): MessageFailure? = null

    /** Одно изменение календаря группы. */
    public suspend fun changeCalendar(
        contactId: String,
        change: chat.inly.messenger.models.calendar.CalendarChange,
    ): MessageFailure? = null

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

    /**
     * Отложенное (C-0069, ADR-076): [text] шифруется и уходит на сервер сразу, а собеседнику — в [deliverAt] (секунды
     * Unix, от минуты до 30 дней вперёд). До доставки — в списке «Запланировано» ([ChatMessage.isScheduled]).
     */
    public suspend fun sendLater(
        text: String,
        contactId: String,
        deliverAt: Long,
        replyTo: String? = null,
        mentions: List<ChatMention> = emptyList(),
        linkPreview: LinkPreview? = null,
    ): MessageFailure? = null

    /** Отложенное вложение с подписью [caption] (C-0069): файл загружается сразу, собеседнику — в [deliverAt]. */
    public suspend fun sendAttachmentLater(
        attachment: ChatAttachment,
        caption: String,
        contactId: String,
        deliverAt: Long,
        replyTo: String? = null,
    ): MessageFailure? = null

    /** Переносит своё отложенное [messageId] на [deliverAt]; `null` — отправить сейчас (C-0069). */
    public suspend fun reschedule(messageId: String, contactId: String, deliverAt: Long?): MessageFailure? = null

    /**
     * Стикер [sticker] (C-0072, ADR-079): в содержимом ссылка `st`, текст — его эмодзи (старые сборки видят эмодзи);
     * [forwarded] — пересылка (ссылка, без перезаливки), [deliverAt] — отложить (C-0069).
     */
    public suspend fun sendSticker(
        sticker: ChatSticker,
        contactId: String,
        replyTo: String? = null,
        forwarded: Boolean = false,
        deliverAt: Long? = null,
    ): MessageFailure? = null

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
