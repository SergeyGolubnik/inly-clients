//
//  OutgoingMessage.swift
//  Inly · Сервисы / Сообщения
//
//  Что делает: тело `POST /v1/messages` (фикстура `messages.request`): `client_id`, контакт, текст, ответ на,
//  «переслано».
//  Зачем: 2.0-B, Ф9 — повтор отправки тем же `client_id` сервер не дублирует (обрыв сети после отправки).
//  Связи: MessagesService, BackendSessionClient+Messages.
//

import Foundation

/// Исходящее сообщение.
struct OutgoingMessage: Equatable {
    /// Ключ идемпотентности.
    let clientID: String
    /// Контакт.
    let contactID: String
    /// Текст (у вложения — подпись, может быть пустым).
    let text: String
    /// Ответ на (id); nil — не ответ.
    var replyTo: String?
    /// Переслано.
    var forwarded = false
    /// Вложение на сервере (Ф9b); nil — без вложения.
    var attachmentID: String?
    /// Конверты сквозного шифрования (C-0049): тогда текст на сервер не уходит.
    var envelopes: [E2eEnvelopeOut]?
    /// Группа (C-0052): упоминания — в шифрованное содержимое (`m`).
    var mentions: [ChatMention] = []
    /// Группа: открытый `mentions` запроса — упомянутые и автор `reply_to` (ADR-072).
    var mentionIDs: [String] = []
    /// Превью ссылки (C-0053) — в шифрованное содержимое (`lp`).
    var linkPreview: LinkPreview?
    /// Видеокружок (C-0054) — `vn` в шифрованное содержимое.
    var videoNote = false
    /// Срок исчезающего (`dt`, C-0068) — таймер чата в момент написания; nil — не исчезает.
    var disappearS: Int?
    /// Сервисное `svc: "dt"` личного чата: новый таймер (`0` — выключить); nil — обычное.
    var disappearSet: Int?
    /// Отложенное (C-0069, ADR-076): открытое время доставки; nil — сразу.
    var deliverAt: Date?
    /// Новый опрос группы (C-0070, ADR-077).
    var poll: ChatPoll?
    /// Стикер (C-0072, ADR-079): в содержимое `st`, `text` — его эмодзи.
    var sticker: ChatSticker?
    /// Тихое изменение списка покупок группы (C-0112).
    var shop: ShoppingChange?
    /// Локальная быстрая фраза. При повторе обязательны конверты, серверу этот признак не передаётся.
    var arrival: Bool?
    /// Голос или закрытие опроса с этим id: сервисное, без строки в ленте, `silent`.
    var pollID: String?
    /// Голос: номера вариантов (пусто — отозвать); nil при `pollID` — закрытие.
    var choices: [Int]?

    /// Адресное сервисное группы (`only`, C-0071): конверты и строка — только этим участникам; только с `silent`.
    var only: [String]?

    /// Тихое сервисное (голос, закрытие, ключ звонка): сервер шлёт sync без пуша.
    var silent: Bool { pollID != nil || only != nil || shop != nil }

    /// JSON-тело запроса.
    var body: [String: Any] {
        // Обязательные поля.
        var object: [String: Any] = ["client_id": clientID, "forwarded": forwarded]
        // Группа (C-0051): ключ чата `g:<id>` уходит как group_id, contact_id нет.
        if let group = GroupChat.groupID(contactID) { object["group_id"] = group } else { object["contact_id"] = contactID }
        if let envelopes {
            object["envelopes"] = envelopes.map(\.json)
        } else if arrival != true, !text.isEmpty {
            object["text"] = text
        }
        if let attachmentID { object["attachment_id"] = attachmentID }
        if let replyTo { object["reply_to"] = replyTo }
        if GroupChat.groupID(contactID) != nil, !mentionIDs.isEmpty { object["mentions"] = mentionIDs }
        if let deliverAt { object["deliver_at"] = Int(deliverAt.timeIntervalSince1970) }
        if silent { object["silent"] = true }
        if let only, GroupChat.groupID(contactID) != nil { object["only"] = only }
        return object
    }
}
