/*
 * ChatMessage.kt
 * Inly Android · Models · Сообщения
 *
 * Что делает: одно сообщение чата так, как его хранит телефон: текст, ответ с цитатой, «переслано», «изменено»,
 * «удалено у всех», доставлено и прочитано, реакции, закреп, вложение и состояние отправки.
 * Зачем: сервер хранит тело только до доставки (ADR-0027 iOS), история живёт на телефоне. Перевода Совы больше нет
 * (ADR-025): хранится только текст, который написал отправитель.
 * Связи: строит MessagesStore из ленты сервера (MessageFeedItem); показывают экраны чата и список «Чаты»; аналог на
 * iOS — ChatMessage.swift.
 */

package chat.inly.messenger.models.messages

import chat.inly.messenger.models.albums.AlbumChange
import chat.inly.messenger.models.calendar.CalendarChange

/**
 * Сообщение чата.
 *
 * @property id id на сервере; своё до ответа сервера — [clientId].
 * @property clientId ключ идемпотентности своего сообщения; у чужого — `null`.
 * @property contactId контакт (моя строка контакта на сервере).
 * @property outgoing своё сообщение.
 * @property text текст (своё — как написал, чужое — тело с сервера); `null` — удалено или тело ещё не пришло.
 * @property sourceLanguage язык оригинала.
 * @property targetLanguage язык собеседника на момент отправки.
 * @property replyTo id сообщения, на которое ответ.
 * @property forwarded переслано.
 * @property createdAt когда создано, секунды Unix.
 * @property editedAt когда изменено; `null` — не менялось.
 * @property deleted удалено у всех.
 * @property senderMemberId группа (C-0051): участник-отправитель (`member_id`); в личном чате — `null`.
 * @property senderName группа: имя, которое отправитель сам написал в содержимое (`n`, protocol/groups.md).
 * @property memberReactions группа: реакции участников `member_id → эмодзи`.
 * @property mentions группа (C-0052): упоминания участников в тексте (`m`, ADR-072).
 * @property linkPreview превью первой ссылки текста (`lp`, C-0053, ADR-073); `image` — картинка превью в [attachment].
 * @property deliveredAt доставлено собеседнику (своё) или квитанция ушла (чужое).
 * @property readAt прочитано собеседником (своё, если отчёты включены у обоих) или мной (чужое).
 * @property reactionMine моя реакция.
 * @property reactionPeer реакция собеседника.
 * @property delivery состояние отправки своего.
 * @property failureCode код отказа сервера (`peer_blocked`, `message_rejected`…), если не отправлено.
 * @property seq курсор ленты сервера, на котором сообщение менялось последний раз.
 * @property attachment вложение; текст тогда — подпись.
 * @property disappearS срок исчезающего (`dt`, C-0068, ADR-075), секунды; `null` — не исчезает.
 * @property expiresAt когда исчезает: `created_at` сервера + [disappearS], секунды Unix; `null` — не исчезает или
 *   своё ещё не принято сервером.
 * @property disappearSet сервисное сообщение «таймер изменён» (`svc: "dt"`, в группе — локальная строка по
 *   `disappear_s`): новый срок, `0` — выключено; `null` — обычное сообщение.
 * @property deliverAt отложенное своё (C-0069, ADR-076): сервер отправит в это время, секунды Unix; `null` — уже
 * @property poll опрос группы (C-0070, ADR-077) с голосами; `null` — не опрос.
 * @property shop тихое изменение списка группы (C-0112).
 * @property cal тихое изменение календаря группы (C-0115).
 * @property alb тихое изменение альбома группы (C-0116); у копии фото рядом [attachment].
 * @property arrival локальный признак быстрой фразы, запрещает отправку без шифрования при повторе.
 * @property sos SOS или отбой (C-0117, ADR-108).
 * @property arrivalMark карточка «Я дома / доехал» (C-0121, ADR-104); `null` — обычное сообщение.
 * @property location геопозиция (C-0118, ADR-105); `null` — обычное сообщение.
 * @property sticker стикер (C-0072, ADR-079); `text` у него — эмодзи; `null` — не стикер.
 *   отправлено или обычное.
 */
public data class ChatMessage(
    val id: String,
    val clientId: String?,
    val contactId: String,
    val outgoing: Boolean,
    val text: String? = null,
    val sourceLanguage: String? = null,
    val targetLanguage: String? = null,
    val replyTo: String? = null,
    val forwarded: Boolean = false,
    val createdAt: Long,
    val editedAt: Long? = null,
    val deleted: Boolean = false,
    val deliveredAt: Long? = null,
    val readAt: Long? = null,
    val reactionMine: String? = null,
    val reactionPeer: String? = null,
    val delivery: MessageDelivery = MessageDelivery.SENT,
    val failureCode: String? = null,
    val seq: Long? = null,
    val attachment: ChatAttachment? = null,
    val senderMemberId: String? = null,
    val senderName: String? = null,
    val memberReactions: Map<String, String> = emptyMap(),
    val mentions: List<ChatMention> = emptyList(),
    val linkPreview: LinkPreview? = null,
    val disappearS: Int? = null,
    val expiresAt: Long? = null,
    val disappearSet: Int? = null,
    val deliverAt: Long? = null,
    val poll: ChatPoll? = null,
    val sticker: ChatSticker? = null,
    val shop: ShoppingChange? = null,
    val arrival: Boolean = false,
    val cal: CalendarChange? = null,
    val alb: AlbumChange? = null,
    val arrivalMark: ArrivalMark? = null,
    val location: ChatLocation? = null,
    val sos: SosMark? = null,
) {
    /** Уходит только в конвертах, в том числе при повторе после перезапуска (ADR-099, ADR-105). */
    public val sealedOnly: Boolean get() = arrival || arrivalMark != null || location != null || sos != null

    /** Отложенное своё, ещё не отправленное сервером (C-0069): не в ленте чата, а в списке «Запланировано». */
    public val isScheduled: Boolean get() = deliverAt != null && !deleted

    /**
     * Скрыто из ленты: покупка, календарь, отложенное или удалённое до отправки (C-0069) — в ленте, списке и поиске
     * его нет.
     */
    public val isUnsent: Boolean get() = deliverAt != null || isGroupData

    /** Чужое, не удалённое и ещё не прочитанное мной; сервисная строка таймера непрочитанной не бывает. */
    public val isUnread: Boolean get() = !outgoing && !deleted && readAt == null && !isService && !isGroupData

    /** Общие данные группы, а не сообщение: покупка (C-0112), календарь (C-0115) или альбом (C-0116). */
    public val isGroupData: Boolean get() = shop != null || cal != null || alb != null

    /** Сервисная строка «таймер исчезающих изменён» (C-0068). */
    public val isService: Boolean get() = disappearSet != null

    /** Истекло к моменту [now] (секунды Unix): стирается целиком (ADR-075). */
    public fun isExpired(now: Long): Boolean = expiresAt?.let { it <= now } == true

    /** Отметка для показа; удалённое у всех — `null`. */
    public val displayArrival: ArrivalMark? get() = if (deleted) null else arrivalMark

    /** SOS для показа; удалённое у всех — `null`. */
    public val displaySos: SosMark? get() = if (deleted) null else sos

    /** Геопозиция для показа; удалённое у всех — `null`. */
    public val displayLocation: ChatLocation? get() = if (deleted) null else location

    /** Стикер для показа; удалённое у всех — `null`. */
    public val displaySticker: ChatSticker? get() = if (deleted) null else sticker

    /** Текст для показа: текст сообщения; удалённое у всех — `null`. */
    public val displayText: String? get() = if (deleted) null else text

    /** Упоминания, годные для текущего текста (удалённое — без упоминаний). */
    public val displayMentions: List<ChatMention> get() = ChatMention.valid(displayText, mentions)

    /** Превью ссылки, годное для текущего текста (удалённое и после правки без этой ссылки — без превью). */
    public val displayLinkPreview: LinkPreview? get() = linkPreview?.takeIf { it.fits(displayText) }

    /** Вложение — картинка превью ссылки, а не фото: рисуется карточкой превью. */
    public val attachmentIsLinkImage: Boolean get() = displayLinkPreview?.image == true && attachment != null

    /** В тексте упомянут участник [memberId]. */
    public fun mentions(memberId: String?): Boolean =
        memberId != null && displayMentions.any { it.memberId.equals(memberId, ignoreCase = true) }

    /** Это сообщение — запись по id или `client_id` [key]. */
    public fun matches(key: String): Boolean = id == key || clientId == key
}
