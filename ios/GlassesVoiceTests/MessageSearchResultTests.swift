//
//  MessageSearchResultTests.swift
//  Inly · Тесты
//
//  Что делает: проверяет поиск по сообщениям во всех чатах — свежие сверху, удалённые и чаты без контакта
//  пропускаются, предел `limit`, фрагмент вокруг совпадения.
//  Зачем: C-0045 — поиск по всей локальной истории из списка чатов.
//  Связи: MessageSearchResult, ChatTimelineBuilder.matching.
//

import XCTest
@testable import GlassesVoice

/// Поиск по сообщениям во всех чатах.
final class MessageSearchResultTests: XCTestCase {
    /// Сообщение чата.
    private func message(_ id: String, chat: String, text: String, at seconds: TimeInterval, deleted: Bool = false) -> ChatMessage {
        var message = ChatMessage(id: id, contactID: chat, outgoing: false, text: text, createdAt: Date(timeIntervalSince1970: seconds),
                                  readAt: nil)
        message.deleted = deleted
        return message
    }

    /// Совпадения из двух чатов, свежие сверху; удалённое и чат без контакта — нет.
    func testSearchAcrossChats() {
        let chats = ["a": [message("a1", chat: "a", text: "Купить хлеб", at: 10), message("a2", chat: "a", text: "хлеб удалён", at: 30, deleted: true)],
                     "b": [message("b1", chat: "b", text: "ХЛЕБ свежий", at: 20)],
                     "gone": [message("g1", chat: "gone", text: "хлеб", at: 40)]]
        let names = ["a": "Анна", "b": "Борис"]
        let found = MessageSearchResult.search(chats: chats, query: "  хлеб ", title: { names[$0] })
        XCTAssertEqual(found.map(\.id), ["b1", "a1"])
        XCTAssertEqual(found.map(\.title), ["Борис", "Анна"])
        XCTAssertTrue(MessageSearchResult.search(chats: chats, query: "   ", title: { names[$0] }).isEmpty)
    }

    /// Не больше `limit` результатов.
    func testLimit() {
        let many = (0..<(MessageSearchResult.limit + 10)).map { message("m\($0)", chat: "a", text: "слово", at: TimeInterval($0)) }
        XCTAssertEqual(MessageSearchResult.search(chats: ["a": many], query: "слово", title: { _ in "А" }).count, MessageSearchResult.limit)
    }

    /// Фрагмент: короткий текст целиком, длинный — с «…» перед совпадением, переносы строк — пробелы.
    func testSnippet() {
        XCTAssertEqual(MessageSearchResult.snippet("Привет\nмир", needle: "мир"), "Привет мир")
        let long = String(repeating: "а", count: 100) + " цель"
        let snippet = MessageSearchResult.snippet(long, needle: "Цель")
        XCTAssertTrue(snippet.hasPrefix("…"))
        XCTAssertTrue(snippet.hasSuffix("цель"))
        XCTAssertEqual(snippet.count, 1 + MessageSearchResult.leadChars + 4)
    }
}
