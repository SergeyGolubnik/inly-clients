//
//  SentMessage.swift
//  Inly · Сервисы / Сообщения
//
//  Что делает: ответ сервера на отправку (фикстура `messages.response`): id, курсор, время.
//  Зачем: 2.0-B, Ф9 — своё сообщение получает настоящий id (по нему потом квитанции, изменение и удаление).
//  Связи: BackendSessionClient+Messages, MessagesService.
//

import Foundation

/// Принятое сервером сообщение.
struct SentMessage: Equatable {
    /// Id на сервере.
    let id: String
    /// Курсор ленты.
    let seq: Int?
    /// Когда создано.
    let createdAt: Date
    /// Отложенное (C-0069): когда сервер его отправит; nil — отправлено сразу.
    var deliverAt: Date?

    /// Разбор ответа; nil — нет id.
    init?(json object: [String: Any]) {
        guard let id = object["id"] as? String else { return nil }
        self.id = id.lowercased()
        seq = (object["seq"] as? NSNumber)?.intValue
        createdAt = MessageFeedItem.date(object["created_at"]) ?? Date()
        deliverAt = MessageFeedItem.date(object["deliver_at"])
    }

    /// Готовый ответ (тесты, фейки).
    init(id: String, seq: Int? = nil, createdAt: Date = Date(), deliverAt: Date? = nil) {
        self.id = id
        self.seq = seq
        self.createdAt = createdAt
        self.deliverAt = deliverAt
    }
}
