/*
 * MessageFeedItem.kt
 * Inly Android · Services · Сообщения
 *
 * Что делает: одна запись ленты `GET /v1/messages`: новое, доставлено или прочитано, изменено, удалено у всех,
 * реакции, закреп. Своё приходит без текста (он есть только на телефоне), чужое — с текстом, пока квитанция не
 * стёрла тело на сервере.
 * Зачем: разбор JSON отдельно от слияния с историей (MessageMerge) проверяется тестом на фикстуре `messages.feed`.
 * Связи: создаёт FeedItemDto; сливает MessageMerge в MessagesStore; аналог на iOS — MessageFeedItem.swift.
 */

package chat.inly.messenger.services.messages

import chat.inly.messenger.models.messages.ArrivalMark
import chat.inly.messenger.models.messages.ChatAttachment
import chat.inly.messenger.models.messages.ChatLocation
import chat.inly.messenger.models.messages.ChatMention
import chat.inly.messenger.models.messages.ChatPoll
import chat.inly.messenger.models.messages.ChatSticker
import chat.inly.messenger.models.messages.LinkPreview
import chat.inly.messenger.models.messages.PollAction
import chat.inly.messenger.models.messages.SosMark
import chat.inly.messenger.services.backend.dto.EnvelopeInDto

/**
 * Запись ленты сообщений.
 *
 * @property id id сообщения.
 * @property seq курсор ленты.
 * @property contactId контакт (моя строка контакта); `null` — контакта у меня нет (удалён).
 * @property outgoing своё сообщение.
 * @property clientId `client_id` своего.
 * @property text тело чужого (до квитанции).
 * @property sourceLanguage язык оригинала.
 * @property targetLanguage язык получателя на момент отправки.
 * @property replyTo ответ на (id).
 * @property forwarded переслано.
 * @property createdAt создано, секунды Unix.
 * @property editedAt изменено.
 * @property deleted удалено у всех.
 * @property deliveredAt доставлено.
 * @property readAt прочитано (своё — только при взаимных отчётах).
 * @property reactionMine моя реакция.
 * @property reactionPeer реакция собеседника.
 * @property pinned общий закреп чата; `null` — сервер без закрепа.
 * @property attachment вложение с данными сервера; `null` — без вложения.
 * @property senderMemberId группа (C-0051): `member_id` отправителя.
 * @property memberReactions группа: реакции участников.
 * @property senderName группа: имя отправителя из содержимого (`n`).
 * @property mentions группа: упоминания из содержимого (`m`, C-0052).
 * @property linkPreview превью ссылки из содержимого (`lp`, C-0053).
 * @property disappearS срок исчезающего из содержимого (`dt`, C-0068); `null` — не исчезает.
 * @property disappearSet сервисное `svc: "dt"`: новый таймер личного чата; `null` — обычное сообщение.
 * @property deliverAt своё отложенное, ещё не отправленное (C-0069); `null` — отправлено.
 * @property poll опрос группы из содержимого (`poll`, C-0070); голосов в нём нет.
 * @property sticker стикер из содержимого (`st`, C-0072).
 * @property pollAction голос или закрытие опроса (`svc: "vote"`/`"poll_close"`): не в ленту, а в опрос.
 * @property skipped неизвестное сервисное (`svc`): в ленту не попадает, квитанция — как обычно.
 * @property shop тихое изменение списка покупок группы (C-0112).
 * @property cal тихое изменение календаря группы (C-0115).
 * @property alb тихое изменение альбома группы (C-0116).
 * @property arrivalMark карточка «Я дома / доехал» из содержимого (`ar`, C-0121).
 * @property location геопозиция из содержимого (`loc`, C-0118).
 * @property sos SOS или отбой из содержимого (`sos`, C-0117).
 */
internal data class MessageFeedItem(
    val id: String,
    val seq: Long,
    val contactId: String?,
    val outgoing: Boolean,
    val clientId: String?,
    val text: String?,
    val sourceLanguage: String?,
    val targetLanguage: String?,
    val replyTo: String?,
    val forwarded: Boolean,
    val createdAt: Long,
    val editedAt: Long?,
    val deleted: Boolean,
    val deliveredAt: Long?,
    val readAt: Long?,
    val reactionMine: String?,
    val reactionPeer: String?,
    val pinned: Boolean?,
    val attachment: ChatAttachment?,
    val envelope: EnvelopeInDto? = null,
    val senderMemberId: String? = null,
    val memberReactions: Map<String, String> = emptyMap(),
    val senderName: String? = null,
    val mentions: List<ChatMention> = emptyList(),
    val linkPreview: LinkPreview? = null,
    val disappearS: Int? = null,
    val disappearSet: Int? = null,
    val skipped: Boolean = false,
    val deliverAt: Long? = null,
    val poll: ChatPoll? = null,
    val pollAction: PollAction? = null,
    val sticker: ChatSticker? = null,
    val arrivalMark: ArrivalMark? = null,
    val location: ChatLocation? = null,
    val sos: SosMark? = null,
    val shop: chat.inly.messenger.models.messages.ShoppingChange? = null,
    val cal: chat.inly.messenger.models.calendar.CalendarChange? = null,
    val alb: chat.inly.messenger.models.albums.AlbumChange? = null,
) {
    /**
     * Когда исчезает: `created_at` сервера + срок (ADR-075); `null` — не исчезает. Отложенное (C-0069) до доставки не
     * исчезает: срок пойдёт от `created_at` доставки.
     */
    val expiresAt: Long? get() = disappearS?.takeIf { it > 0 && deliverAt == null }?.let { createdAt + it }

    /** Есть что показать: текст, вложение или строка таймера. */
    val hasBody: Boolean get() = text != null || attachment != null || disappearSet != null || isGroupData

    /** Общие данные группы: покупка, календарь или альбом. */
    val isGroupData: Boolean get() = shop != null || cal != null || alb != null
}
