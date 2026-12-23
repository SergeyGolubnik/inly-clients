//
//  MessageFeedItem.swift
//  Inly · Сервисы / Сообщения
//
//  Что делает: одна запись ленты `GET /v1/messages` (backend/API.md «Сообщения», фикстура `messages.feed`): новое,
//  доставлено/прочитано, изменено, удалено у всех, реакции. Своё приходит без текста (он есть только на телефоне),
//  чужое — с текстом, пока квитанция не стёрла тело на сервере.
//  Зачем: 2.0-B, Ф9 — разбор JSON отдельно от слияния с историей (`ChatMessage+Feed`) проверяется тестом на фикстуре.
//  Связи: BackendSessionClient+Messages, ChatMessage+Feed, MessagesService.
//

import Foundation

/// Запись ленты сообщений.
struct MessageFeedItem: Equatable {
    /// Id сообщения.
    let id: String
    /// Курсор ленты.
    let seq: Int
    /// Контакт (моя строка контакта); nil — контакта у меня нет (удалён).
    let contactID: String?
    /// Своё сообщение.
    let outgoing: Bool
    /// `client_id` своего.
    let clientID: String?
    /// Тело чужого (до квитанции).
    var text: String?
    /// Ответ на (id).
    let replyTo: String?
    /// Переслано.
    let forwarded: Bool
    /// Создано.
    let createdAt: Date
    /// Изменено.
    let editedAt: Date?
    /// Удалено у всех.
    let deleted: Bool
    /// Доставлено.
    let deliveredAt: Date?
    /// Прочитано (своё — только при взаимных отчётах).
    let readAt: Date?
    /// Моя реакция.
    let reactionMine: String?
    /// Реакция собеседника.
    let reactionPeer: String?
    /// Общий закреп чата (Ф9c часть 2); nil — сервер без закрепа.
    let pinned: Bool?
    /// Вложение (Ф9b); nil — без вложения.
    var attachment: MessageFeedAttachment?
    /// Конверт для этого устройства (C-0049, protocol/e2e.md); расшифровывает SealedMessagesBackend.
    var envelope: E2eEnvelopeIn?
    /// Группа (C-0051): `member_id` отправителя; личный чат — nil.
    let senderMemberID: String?
    /// Группа: реакции участников `member_id → эмодзи`.
    let memberReactions: [String: String]
    /// Группа: имя отправителя из содержимого (`n`) — ставит расшифровка.
    var senderName: String?
    /// Группа (C-0052): упоминания из содержимого (`m`); nil — нет.
    var mentions: [ChatMention]?
    /// Превью ссылки из содержимого (`lp`, C-0053) — ставит расшифровка.
    var linkPreview: LinkPreview?
    /// Срок исчезающего из содержимого (`dt`, C-0068) — ставит расшифровка; nil — не исчезает.
    var disappearS: Int?
    /// Сервисное `svc: "dt"`: новый таймер личного чата; nil — обычное сообщение.
    var disappearSet: Int?
    /// Неизвестное сервисное (`svc`): в ленту не попадает, квитанция — как обычно.
    var skipped = false
    /// Своё отложенное, ещё не отправленное (C-0069); nil — отправлено.
    var deliverAt: Date?
    /// Опрос группы из содержимого (`poll`, C-0070); голосов в нём нет.
    var poll: ChatPoll?
    /// Голос или закрытие опроса (`svc: "vote"`/`"poll_close"`): не в ленту, а в опрос.
    var pollAction: PollAction?
    /// Стикер из содержимого (`st`, C-0072).
    var sticker: ChatSticker?
    /// Тихое изменение списка покупок группы (C-0112).
    var shop: ShoppingChange?
    /// Расшифрованное изменение календаря группы.
    var cal: CalendarChange?
    /// Расшифрованное изменение альбома группы.
    var alb: AlbumChange?
    /// Отметка из содержимого (`ar`, C-0121).
    var arrivalMark: ArrivalMark?
    /// SOS или отбой из конверта (C-0117).
    var sos: SosMark?
    /// Геопозиция из содержимого (`loc`, C-0118).
    var location: ChatLocation?

    /// Когда исчезает: `created_at` сервера + срок (ADR-075); nil — не исчезает. Отложенное (C-0069) до доставки не
    /// исчезает: срок пойдёт от `created_at` доставки.
    var expiresAt: Date? {
        guard let disappearS, disappearS > 0, deliverAt == nil else { return nil }
        return createdAt.addingTimeInterval(TimeInterval(disappearS))
    }

    /// Включая покупки с другого моего устройства, которым тоже нужна квитанция.
    var hasBody: Bool { text != nil || attachment != nil || disappearSet != nil || isGroupData }

    /// Покупка, событие или альбом группы.
    var isGroupData: Bool { shop != nil || cal != nil || alb != nil }

    /// Разбор записи; nil — нет id или курсора.
    init?(json: Any?) {
        guard let object = json as? [String: Any], let id = object["id"] as? String,
              let seq = (object["seq"] as? NSNumber)?.intValue else { return nil }
        self.id = id.lowercased()
        self.seq = seq
        // Группа (C-0051): ключ чата — `g:<group_id>`, история и слияние те же.
        contactID = (object["group_id"] as? String).map(GroupChat.key) ?? (object["contact_id"] as? String)?.lowercased()
        senderMemberID = (object["sender_member_id"] as? String)?.lowercased()
        outgoing = object["direction"] as? String == "out"
        clientID = object["client_id"] as? String
        text = object["text"] as? String
        replyTo = (object["reply_to"] as? String)?.lowercased()
        forwarded = object["forwarded"] as? Bool ?? false
        createdAt = Self.date(object["created_at"]) ?? Date()
        editedAt = Self.date(object["edited_at"])
        deleted = object["deleted"] as? Bool ?? false
        deliveredAt = Self.date(object["delivered_at"])
        readAt = Self.date(object["read_at"])
        // Реакции: моя и собеседника.
        let reactions = object["reactions"] as? [String: Any] ?? [:]
        reactionMine = reactions["mine"] as? String
        reactionPeer = reactions["peer"] as? String
        memberReactions = reactions["members"] as? [String: String] ?? [:]
        pinned = object["pinned"] as? Bool
        attachment = MessageFeedAttachment(json: object["attachment"])
        envelope = E2eEnvelopeIn(json: object["envelope"])
        deliverAt = outgoing ? Self.date(object["deliver_at"]) : nil
    }

    /// Unix-секунды → дата; nil — поля нет или оно `null`.
    static func date(_ value: Any?) -> Date? {
        (value as? NSNumber).map { Date(timeIntervalSince1970: $0.doubleValue) }
    }
}
