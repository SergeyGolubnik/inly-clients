//
//  CallGuestChatTests.swift
//  Inly · Тесты звонков
//
//  Что делает: чат с гостем по ссылке во время звонка — команда `message` реле, ответы `message_sent`,
//  `message_failed` (`chat_unavailable` прячет чат), реплика гостя, непрочитанные при закрытом листе, разбор кадров
//  реле; строка реплики для показа.
//  Зачем: 2.0-B, Ф9 (вопрос 11a): окно чата на странице `/c/<код>` и ответ из приложения звонящего.
//  Связи: CallGuestChat, CallSignal, CallCommand, CallChatRow.
//

import XCTest
@testable import GlassesVoice

/// Тесты чата с гостем.
@MainActor
final class CallGuestChatTests: XCTestCase {
    /// Своя реплика: команда реле, затем «передано».
    func testSendAndDelivered() throws {
        let chat = CallGuestChat()
        XCTAssertNil(chat.prepare("   "), "empty text sends nothing")
        let command = try XCTUnwrap(chat.prepare(" Hola "))
        guard case .chat(let clientID, let text) = command else { return XCTFail("chat command") }
        XCTAssertEqual(text, "Hola")
        XCTAssertTrue(command.text.contains(#""type":"message""#))
        XCTAssertEqual(chat.lines.first?.state, .sending)
        chat.receive(.chatSent(clientID: clientID, id: "srv-1"))
        XCTAssertEqual(chat.lines.first?.id, "srv-1")
        XCTAssertEqual(chat.lines.first?.state, .sent)
        XCTAssertEqual(CallChatRow(line: chat.lines[0]).statusSymbol, InlySymbol.messageSent)
        let second = try XCTUnwrap(chat.prepare("Adiós"))
        guard case .chat(let secondID, _) = second else { return XCTFail("chat command") }
        chat.receive(.chatSent(clientID: secondID, id: "srv-2"))
        XCTAssertNil(CallChatRow(line: chat.lines[1]).footnote, "подписи про перевод в пузыре нет (ADR-025)")
    }

    /// Реплика гостя: текст в пузыре; при закрытом листе — непрочитанная.
    func testGuestMessageAndUnread() {
        let chat = CallGuestChat()
        chat.receive(.chatMessage(id: "g1", text: "Hello", at: 1_760_500_000))
        chat.receive(.chatMessage(id: "g1", text: "Hello", at: 1_760_500_000))
        XCTAssertEqual(chat.lines.count, 1, "a repeated frame is not duplicated")
        XCTAssertEqual(chat.unread, 1)
        let row = CallChatRow(line: chat.lines[0])
        XCTAssertEqual(row.text, "Hello")
        chat.isOpen = true
        XCTAssertEqual(chat.unread, 0)
    }

    /// Отказ реле: «недоступно» прячет чат; обрыв — «отправляется» становится «не отправлено».
    func testFailures() throws {
        let chat = CallGuestChat()
        guard case .chat(let id, _) = try XCTUnwrap(chat.prepare("Hi")) else { return XCTFail("chat command") }
        chat.receive(.chatFailed(clientID: id, code: "chat_unavailable"))
        XCTAssertTrue(chat.isUnavailable)
        XCTAssertNil(chat.prepare("Again"), "no chat with an app peer")
        XCTAssertEqual(CallChatRow(line: chat.lines[0]).footnote, L10n.Call.chatUnavailable)
        let other = CallGuestChat()
        _ = other.prepare("Hi")
        other.connectionLost()
        XCTAssertEqual(other.lines.first?.state, .failed("peer_offline"))
        other.reset()
        XCTAssertTrue(other.lines.isEmpty)
    }

    /// Кадры реле чата разбираются по контракту (backend/API.md «Реле»).
    func testSignalParsing() {
        XCTAssertEqual(CallSignal.parse(["type": "message", "id": "m", "from": "callee", "text": "Hi", "at": 5]),
                       .chatMessage(id: "m", text: "Hi", at: 5))
        XCTAssertEqual(CallSignal.parse(["type": "message_sent", "client_id": "c", "id": "m"]),
                       .chatSent(clientID: "c", id: "m"))
        XCTAssertEqual(CallSignal.parse(["type": "message_failed", "client_id": "c", "code": "peer_offline"]),
                       .chatFailed(clientID: "c", code: "peer_offline"))
    }
}
