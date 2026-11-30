//
//  MessagesArchive.swift
//  Inly · Сервисы / Сообщения
//
//  Что делает: то, что `MessagesStore` пишет на диск одним JSON: история по контактам, курсор ленты, черновики,
//  «Переводить входящие» по чатам.
//  Зачем: 2.0-B, Ф9 — история чатов живёт только на телефоне (ADR-0027: сервер хранит тело до доставки); формат —
//  Codable с необязательными полями, чтобы новые поля не ломали старый файл.
//  Связи: MessagesStore, ChatMessage.
//

import Foundation

/// Файл истории сообщений.
struct MessagesArchive: Codable, Equatable {
    /// Версия формата.
    var version = 1
    /// Сообщения по id контакта.
    var chats: [String: [ChatMessage]] = [:]
    /// Курсор ленты сервера: всё до него уже забрано.
    var cursor = 0
    /// Черновики по id контакта.
    var drafts: [String: String] = [:]
    /// «Переводить входящие» по id контакта (нет записи — по умолчанию: да при другом языке).
    var translateIncoming: [String: Bool] = [:]
}
