//
//  MessageSearchResult.swift
//  Inly · Общение · Отображение
//
//  Что делает: найденное сообщение для блока «Сообщения» в поиске списка чатов: имя собеседника, фрагмент текста
//  вокруг совпадения, дата; сборка результатов по всей локальной истории (свежие сверху, не больше `limit`).
//  Зачем: C-0045 — поиск по сообщениям во всех чатах; история целиком в памяти, поиск локальный (E2E, сервер текста не видит).
//  Связи: ChatTimelineBuilder.matching, MessagesStore (archive), CommunicationViewModel, CommunicationMessageResultsSection.
//

import Foundation

/// Найденное сообщение.
struct MessageSearchResult: Identifiable, Equatable {
    /// Id сообщения.
    let id: String
    /// Чат.
    let contactID: String
    /// Имя собеседника.
    let title: String
    /// Фрагмент текста с совпадением.
    let snippet: String
    /// Время сообщения.
    let createdAt: Date

    /// Больше результатов не показываем: список — подсказка, точный поиск — внутри чата.
    static let limit = 50
    /// Символов до совпадения во фрагменте.
    static let leadChars = 24

    /// Результаты по всем чатам: совпадения из `ChatTimelineBuilder.matching`, свежие сверху.
    static func search(chats: [String: [ChatMessage]], query: String, title: (String) -> String?) -> [MessageSearchResult] {
        // Запрос без пробелов по краям.
        let needle = query.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !needle.isEmpty else { return [] }
        // Совпадения с именами чатов; чаты без контакта (удалён) пропускаем.
        let found: [(ChatMessage, String)] = chats.flatMap { contactID, messages -> [(ChatMessage, String)] in
            guard let name = title(contactID) else { return [] }
            return ChatTimelineBuilder.matching(messages, query: needle).map { ($0, name) }
        }
        return found.sorted { $0.0.createdAt > $1.0.createdAt }.prefix(limit).map { message, name in
            MessageSearchResult(id: message.id, contactID: message.contactID, title: name,
                                snippet: snippet(message.text ?? "", needle: needle), createdAt: message.createdAt)
        }
    }

    /// Фрагмент: одна строка, начало — за `leadChars` символов до совпадения (с «…»).
    static func snippet(_ text: String, needle: String) -> String {
        // Текст в одну строку.
        let flat = text.replacingOccurrences(of: "\n", with: " ")
        guard let range = flat.range(of: needle, options: [.caseInsensitive, .diacriticInsensitive]) else { return flat }
        // Начало фрагмента.
        let start = flat.index(range.lowerBound, offsetBy: -leadChars, limitedBy: flat.startIndex) ?? flat.startIndex
        return start == flat.startIndex ? flat : "…" + flat[start...]
    }
}
