//
//  ChatMessage+Feed.swift
//  Inly · Сервисы / Сообщения
//
//  Что делает: слияние записи ленты сервера с сообщением на телефоне: новое чужое — из записи; своё — id и курсор
//  вместо `client_id`, доставлено/прочитано; изменённое чужое — новый текст; удалённое у всех — без текста;
//  реакции — как прислал сервер.
//  Зачем: 2.0-B, Ф9 — лента приходит изменениями (одно сообщение может прийти несколько раз), а тело своего сообщения
//  сервер не возвращает: его текст хранит только телефон.
//  Связи: ChatMessage, MessageFeedItem, MessagesStore (`apply`), MessagesStoreTests.
//

import Foundation

/// Слияние с лентой сервера.
extension ChatMessage {
    /// Новое сообщение из записи ленты (чужое — с телом; своё с другого моего устройства — с телом, C-0042).
    init(item: MessageFeedItem, contactID: String) {
        self.init(id: item.id, clientID: item.clientID, contactID: contactID, outgoing: item.outgoing, text: item.text,
                  replyTo: item.replyTo, forwarded: item.forwarded, createdAt: item.createdAt)
        attachment = item.attachment?.attachment
        mentions = item.mentions
        linkPreview = item.linkPreview
        poll = item.poll
        sticker = item.sticker
        arrivalMark = item.arrivalMark
        sos = item.sos
        location = item.location?.started(item.createdAt)
        apply(item)
    }

    /// Обновляет сообщение по записи ленты.
    mutating func apply(_ item: MessageFeedItem) {
        id = item.id
        seq = item.seq
        if let clientID = item.clientID { self.clientID = clientID }
        delivery = .sent
        failureCode = nil
        // Своё упорядочено по времени телефона (сразу при отправке), чужое — по времени сервера. Своё отложенное
        // (C-0069) в момент доставки встаёт на время сервера — там, где его увидел собеседник.
        let delivered = outgoing && deliverAt != nil && item.deliverAt == nil && !item.deleted
        if !outgoing || delivered { createdAt = item.createdAt }
        deliverAt = outgoing ? item.deliverAt : nil
        replyTo = item.replyTo
        forwarded = item.forwarded
        deleted = item.deleted
        // Заглушка «Не удалось расшифровать» и переотправленный конверт (C-0064, ADR-068).
        let stub = L10n.Chat.messageUnreadable
        let placeholder = item.text == stub
        if item.deleted {
            text = nil
            attachment = nil
            mentions = nil
            linkPreview = nil
        } else if text == stub, !placeholder {
            // Была заглушка — пришёл новый конверт: текст и настоящее вложение вместо заглушки.
            text = item.text
            mentions = item.mentions
            linkPreview = item.linkPreview
            attachment = item.attachment?.attachment
            attachment?.serverID = item.attachment?.id
            attachment?.available = item.attachment?.available ?? false
        } else if placeholder, text != nil || attachment != nil {
            // Повтор уже расшифрованного (конверт стёрт) — заглушка не затирает тело (ERR-0077).
        } else if let remote = item.attachment {
            // Вложение: своё — файл уже здесь (сервер даёт id и «лежит ли»), чужое — пузырь по данным сервера.
            if attachment == nil { attachment = remote.attachment }
            attachment?.serverID = remote.id
            attachment?.available = remote.available
        } else if let body = item.text, body != text {
            // Чужое изменено (или пришло впервые) или своё с другого моего устройства (C-0042, ADR-056): новый текст.
            text = body
            mentions = item.mentions
            linkPreview = item.linkPreview
        }
        editedAt = item.editedAt
        deliveredAt = item.deliveredAt ?? deliveredAt
        readAt = item.readAt ?? readAt
        reactionMine = item.reactionMine
        reactionPeer = item.reactionPeer
        if let member = item.senderMemberID { senderMemberID = member }
        if let name = item.senderName { senderName = name }
        memberReactions = item.memberReactions.isEmpty ? nil : item.memberReactions
        // Опрос (C-0070): определение — из содержимого один раз, голоса копит MessagesStore; удалённое — без опроса.
        if item.deleted { poll = nil } else if poll == nil { poll = item.poll }
        // Стикер (C-0072): правки нет — берётся один раз; удалённое — без стикера.
        if item.deleted { sticker = nil } else if sticker == nil { sticker = item.sticker }
        if shop == nil { shop = item.shop }
        if cal == nil { cal = item.cal }
        if alb == nil { alb = item.alb }
        applyCards(item)
        applyTimer(item)
    }

    /// Карточки отметки (C-0121) и геопозиции (C-0118). Запись без тела (квитанция, заглушка) их не меняет; правка
    /// текстом без карточки от другого клиента возвращает обычный текст; удалённое — без карточек.
    private mutating func applyCards(_ item: MessageFeedItem) {
        if item.deleted {
            arrivalMark = nil
            sos = nil
            location = nil
            return
        }
        guard let body = item.text, body != L10n.Chat.messageUnreadable else { return }
        arrivalMark = item.arrivalMark
        sos = item.sos
        let next = item.location?.started(item.createdAt)
        if let known = location, let next { location = known.updated(by: next) } else { location = next }
    }

    /// Срок исчезающего после слияния с `item` (C-0068): правка `dt` не меняет и не переносит (e2e.md) — известный срок
    /// остаётся, новый берётся только у сообщения без срока (своё с другого устройства, вылеченная заглушка).
    private mutating func applyTimer(_ item: MessageFeedItem) {
        if disappearS == nil { disappearS = item.disappearS }
        // Отложенное (C-0069) до доставки не исчезает; срок — от `created_at` доставки.
        if item.deliverAt != nil {
            expiresAt = nil
        } else if expiresAt == nil {
            expiresAt = item.expiresAt ?? disappearS.flatMap { $0 > 0 ? item.createdAt.addingTimeInterval(TimeInterval($0)) : nil }
        }
        if disappearSet == nil { disappearSet = item.disappearSet }
    }
}

/// Перенесённая история.
extension ChatMessage {
    /// Тело из пакета `copy` для этого сообщения без тела: лента нового телефона могла прийти раньше пакета — без
    /// конверта для этого устройства, то есть без текста (C-0066, С5 F24). Сообщение с телом не трогается; nil — нечего.
    func filled(from copy: ChatMessage) -> ChatMessage? {
        let empty = !deleted && !isGroupData && attachment == nil && (text == nil || text == L10n.Chat.messageUnreadable)
        guard empty, !copy.deleted, copy.text != nil || copy.attachment != nil || copy.isGroupData else { return nil }
        var result = self
        result.text = copy.text
        result.shop = copy.shop
        result.cal = copy.cal
        result.alb = copy.alb
        result.attachment = copy.attachment
        result.mentions = copy.mentions
        result.linkPreview = copy.linkPreview
        if result.senderName == nil { result.senderName = copy.senderName }
        if result.memberReactions?.isEmpty ?? true { result.memberReactions = copy.memberReactions }
        if result.disappearS == nil { result.disappearS = copy.disappearS }
        if result.expiresAt == nil { result.expiresAt = copy.expiresAt }
        if result.disappearSet == nil { result.disappearSet = copy.disappearSet }
        if result.poll == nil { result.poll = copy.poll }
        if result.sticker == nil { result.sticker = copy.sticker }
        if result.arrivalMark == nil { result.arrivalMark = copy.arrivalMark }
        if result.sos == nil { result.sos = copy.sos }
        if result.location == nil { result.location = copy.location }
        return result
    }
}
