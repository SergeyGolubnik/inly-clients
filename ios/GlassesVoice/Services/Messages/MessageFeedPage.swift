//
//  MessageFeedPage.swift
//  Inly · Сервисы / Сообщения
//
//  Что делает: порция ленты `GET /v1/messages?since=` — записи, курсор следующей порции и «есть ещё».
//  Зачем: 2.0-B, Ф9 — синхронизация забирает ленту порциями до `more: false`.
//  Связи: BackendSessionClient+Messages, MessagesService.
//

import Foundation

/// Порция ленты сообщений.
struct MessageFeedPage: Equatable {
    /// Записи по возрастанию курсора.
    let items: [MessageFeedItem]
    /// Курсор: следующий запрос — с него.
    let next: Int
    /// Есть ещё записи.
    let more: Bool
}
