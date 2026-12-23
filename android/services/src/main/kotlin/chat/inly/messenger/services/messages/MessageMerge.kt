/*
 * MessageMerge.kt
 * Inly Android · Services · Сообщения
 *
 * Что делает: сливает запись ленты сервера с сообщением на телефоне: новое чужое берётся из записи; у своего меняются
 * id и курсор (вместо `client_id`), доставлено и прочитано; изменённое чужое получает новый текст; удалённое у всех
 * теряет текст и вложение; реакции — как прислал сервер.
 * Зачем: лента приходит изменениями — одно сообщение может прийти несколько раз; тело своего сообщения сервер отдаёт
 * только другому устройству учётной записи (C-0042, ADR-056), написавшему его — нет.
 * Связи: пользуется MessagesStore.apply; аналог на iOS — ChatMessage+Feed.swift; проверяет MessageMergeTest.
 */

package chat.inly.messenger.services.messages

import chat.inly.messenger.models.messages.ChatLocation
import chat.inly.messenger.models.messages.ChatMessage
import chat.inly.messenger.models.messages.MessageDelivery
import chat.inly.messenger.services.e2e.SealedMessagesBackend

/**
 * Новое сообщение из записи ленты [item] контакта [contactId]: чужое — с телом, своё
 * с другого моего устройства — с телом (C-0042).
 */
internal fun newMessage(item: MessageFeedItem, contactId: String): ChatMessage =
    ChatMessage(
        id = item.id,
        clientId = item.clientId,
        contactId = contactId,
        outgoing = item.outgoing,
        text = item.text,
        sourceLanguage = item.sourceLanguage,
        targetLanguage = item.targetLanguage,
        replyTo = item.replyTo,
        forwarded = item.forwarded,
        createdAt = item.createdAt,
        attachment = item.attachment,
        mentions = item.mentions,
        linkPreview = item.linkPreview,
        poll = item.poll,
        sticker = item.sticker,
        arrivalMark = item.arrivalMark,
        location = item.location?.startedAt(item.createdAt),
        sos = item.sos,
    ).merged(item)

/**
 * Срок исчезающего после слияния с [item] (C-0068): правка `dt` не меняет и не переносит (e2e.md) — известный срок
 * остаётся, новый берётся только у сообщения без срока (своё с другого устройства, вылеченная заглушка).
 */
private fun ChatMessage.withTimer(item: MessageFeedItem): ChatMessage = copy(
    disappearS = disappearS ?: item.disappearS,
    // Отложенное (C-0069) до доставки не исчезает; срок — от `created_at` доставки.
    expiresAt = if (item.deliverAt != null) {
        null
    } else {
        expiresAt ?: item.expiresAt ?: disappearS?.takeIf { it > 0 }?.let { item.createdAt + it }
    },
    disappearSet = disappearSet ?: item.disappearSet,
)

/** Сообщение после слияния с записью ленты [item]. */
internal fun ChatMessage.merged(item: MessageFeedItem): ChatMessage {
    // Общие поля: id, курсор, состояние отправки; чужое упорядочено по времени сервера, своё — по времени телефона.
    // Своё отложенное (C-0069) в момент доставки встаёт на время сервера: в ленте оно там, где его увидел собеседник.
    val delivered = outgoing && deliverAt != null && item.deliverAt == null && !item.deleted
    val base = copy(
        id = item.id,
        seq = item.seq,
        clientId = item.clientId ?: clientId,
        delivery = MessageDelivery.SENT,
        failureCode = null,
        createdAt = if (outgoing && !delivered) createdAt else item.createdAt,
        deliverAt = if (outgoing) item.deliverAt else null,
        replyTo = item.replyTo,
        forwarded = item.forwarded,
        sourceLanguage = item.sourceLanguage ?: sourceLanguage,
        targetLanguage = item.targetLanguage ?: targetLanguage,
        deleted = item.deleted,
    )
    return base.withBody(item, original = this).copy(
        editedAt = item.editedAt,
        deliveredAt = item.deliveredAt ?: deliveredAt,
        readAt = item.readAt ?: readAt,
        reactionMine = item.reactionMine,
        reactionPeer = item.reactionPeer,
        senderMemberId = item.senderMemberId ?: senderMemberId,
        senderName = item.senderName ?: senderName,
        memberReactions = item.memberReactions,
    ).withTimer(item).withPoll(item).withCards(item, original = this)
}

/** Срок трансляции — от времени сервера [createdAt]: общие часы для всех получателей (C-0118). */
private fun ChatLocation.startedAt(createdAt: Long): ChatLocation =
    if (until == null) copy(until = liveSeconds?.let { createdAt + it }) else this

/**
 * Карточки отметки (C-0121) и геопозиции (C-0118). Запись без тела (квитанция, заглушка) их не меняет; правка текстом
 * без карточки от другого клиента возвращает обычный текст; удалённое — без карточек.
 */
private fun ChatMessage.withCards(item: MessageFeedItem, original: ChatMessage): ChatMessage {
    if (item.deleted) return copy(arrivalMark = null, location = null, sos = null)
    if (item.text == null || item.text == SealedMessagesBackend.unreadable()) return this
    val next = item.location?.startedAt(item.createdAt)
    val known = original.location
    return copy(
        arrivalMark = item.arrivalMark,
        sos = item.sos,
        location = if (known != null && next != null) known.updatedBy(next) else next,
    )
}

/** Опрос (C-0070): определение — из содержимого один раз, голоса копит MessagesStore; удалённое — без опроса. */
private fun ChatMessage.withPoll(item: MessageFeedItem): ChatMessage =
    copy(
        poll = if (item.deleted) null else poll ?: item.poll,
        shop = shop ?: item.shop,
        cal = cal ?: item.cal,
        alb = alb ?: item.alb,
    )

/**
 * Тело сообщения после слияния: удалено у всех; вложение сервера; чужой текст изменён или пришёл впервые.
 * [original] — сообщение до слияния: сравнивается текст и берётся прежнее вложение.
 */
private fun ChatMessage.withBody(item: MessageFeedItem, original: ChatMessage): ChatMessage {
    // Вложение записи ленты.
    val remote = item.attachment
    // Повтор расшифрованного после квитанции: конверт стёрт, пришла заглушка C-0060 — тело остаётся (ERR-0077).
    val placeholder = item.text == SealedMessagesBackend.unreadable()
    // Была заглушка, пришёл переотправленный конверт (C-0064): текст и настоящее вложение — вместо заглушки.
    val healed = !placeholder && !item.deleted && original.text == SealedMessagesBackend.unreadable()
    return when {
        item.deleted -> copy(text = null, attachment = null, mentions = emptyList(), linkPreview = null, sticker = null)
        healed -> healed(item, original)
        placeholder && (original.text != null || original.attachment != null) -> this
        remote != null -> copy(
            attachment = (original.attachment ?: remote).copy(serverId = remote.serverId, available = remote.available),
        )
        // Чужой текст — новый или изменённый; свой приходит с телом только с другого моего устройства (C-0042).
        item.text != null && item.text != original.text -> copy(
            text = item.text,
            mentions = item.mentions,
            linkPreview = item.linkPreview,
            sticker = item.sticker ?: original.sticker,
        )
        else -> this
    }
}

/** Переотправленный конверт (C-0064) вместо заглушки: текст и вложение с настоящими типом и именем. */
private fun ChatMessage.healed(item: MessageFeedItem, original: ChatMessage): ChatMessage {
    val remote = item.attachment
    val kept = original.attachment?.takeIf { it.isLocal && it.mime == remote?.mime }
    return copy(
        text = item.text,
        attachment = remote?.let { kept ?: it },
        mentions = item.mentions,
        linkPreview = item.linkPreview,
        sticker = item.sticker,
    )
}

/** Покупка и событие хранятся без текста, но целиком восстановлены. */
private fun ChatMessage.hasLocalBody(): Boolean =
    isGroupData || attachment != null || (text != null && text != SealedMessagesBackend.unreadable())

/**
 * Тело из перенесённой истории [copy] для этого сообщения без тела: лента нового телефона могла прийти раньше пакета —
 * без конверта для этого устройства, то есть без текста (C-0066, С5 F24). Сообщение с телом не трогается; `null` —
 * дополнять нечего.
 */
internal fun ChatMessage.filledFrom(copy: ChatMessage): ChatMessage? {
    // Без тела: не удалено, нет вложения, текст пуст или заглушка «Не удалось расшифровать».
    val empty = !deleted && !hasLocalBody()
    // В пакете тело есть.
    val hasBody = !copy.deleted && copy.hasLocalBody()
    if (!empty || !hasBody) return null
    return copy(
        text = copy.text,
        attachment = copy.attachment,
        mentions = copy.mentions,
        linkPreview = copy.linkPreview,
        senderName = senderName ?: copy.senderName,
        memberReactions = memberReactions.ifEmpty { copy.memberReactions },
        disappearS = disappearS ?: copy.disappearS,
        expiresAt = expiresAt ?: copy.expiresAt,
        disappearSet = disappearSet ?: copy.disappearSet,
        poll = poll ?: copy.poll,
        sticker = sticker ?: copy.sticker,
        shop = copy.shop,
        cal = copy.cal,
        alb = copy.alb,
        arrivalMark = arrivalMark ?: copy.arrivalMark,
        location = location ?: copy.location,
        sos = sos ?: copy.sos,
    )
}
