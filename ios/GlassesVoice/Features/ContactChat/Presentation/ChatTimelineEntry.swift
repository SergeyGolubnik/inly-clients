//
//  ChatTimelineEntry.swift
//  Inly · Экран контакта · Отображение
//
//  Что делает: одна строка ленты чата: разделитель дня, «Новые сообщения», строка таймера исчезающих, звонок или
//  сообщение.
//  Зачем: 2.0-B, Ф9 — лента «как в WhatsApp» (владелец 12.10): сообщения и звонки вперемешку по времени, разделители
//  дат и «новые сообщения»; строки готовы для вью (ADR-0009).
//  Куда открыть ленту — `openingTarget` (15.10, ERR-0226: один `defaultScrollAnchor` у ленивой ленты не держал низ).
//  Связи: ChatTimelineBuilder (собирает), ChatTimelineItem (звонок), ChatMessageRow (сообщение), ContactChatScreen.
//

import Foundation

/// Строка ленты чата.
enum ChatTimelineEntry: Identifiable, Equatable {
    /// Разделитель дня («Сегодня», «12 окт.»); `id` — день.
    case day(id: String, title: String)
    /// «Новые сообщения» перед первым непрочитанным.
    case newMessages
    /// Сервисная строка таймера исчезающих («Ты включил(а)…», C-0068): по центру, как разделитель дня, без пузыря.
    case service(id: String, text: String)
    /// Звонок.
    case call(ChatTimelineItem)
    /// Сообщение.
    case message(ChatMessageRow)

    /// Id строки (уникален в ленте).
    var id: String {
        switch self {
        case .day(let id, _): return "day-" + id
        case .newMessages: return "new-messages"
        case .service(let id, _): return "service-" + id
        case .call(let item): return "call-" + item.id
        case .message(let row): return Self.messageEntryID(row.id)
        }
    }

    /// Id строки ленты для сообщения (прокрутка к найденному; Ф9c).
    static func messageEntryID(_ messageID: String) -> String { "message-" + messageID }
}

/// Цель прокрутки ленты при открытии чата.
extension ChatTimelineEntry {
    /// Куда прокрутить ленту при открытии чата (приёмка Ф9 15.10, ERR-0226).
    struct ScrollTarget: Equatable {
        /// Id строки ленты.
        let id: String
        /// true — строку поставить к верху экрана («Новые сообщения»), false — к низу (последняя строка).
        let atTop: Bool
    }

    /// Открытие чата: «Новые сообщения», если есть непрочитанные (как в WhatsApp), иначе последняя строка; nil — пусто.
    static func openingTarget(in entries: [ChatTimelineEntry]) -> ScrollTarget? {
        if entries.contains(.newMessages) { return ScrollTarget(id: ChatTimelineEntry.newMessages.id, atTop: true) }
        return entries.last.map { ScrollTarget(id: $0.id, atTop: false) }
    }
}
