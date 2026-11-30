//
//  MessagePushTests.swift
//  Inly · Тесты сообщений
//
//  Что делает: пуш «Новое сообщение» — касание открывает чат контакта (PushTap → AppNavigation), контакт из тела пуша
//  только UUID, категория уведомления с полем «Ответить».
//  Зачем: 2.0-B, Ф9 — пуш без имени и текста ведёт в нужный чат; ответ диктовкой с часов идёт через категорию.
//  Связи: PushTap, PushLink, MessageNotifications, AppNavigation.
//

import XCTest
import UserNotifications
@testable import GlassesVoice

/// Тесты пуша сообщения.
@MainActor
final class MessagePushTests: XCTestCase {
    /// Контакт пуша.
    private let contact = "5f0c1d2e-3a4b-4c5d-8e6f-7a8b9c0d1e2f"

    /// Тело пуша сервера (lib/message-service.mjs `alert`).
    private var userInfo: [AnyHashable: Any] {
        ["aps": ["alert": ["loc-key": "push.message.new"], "category": MessageNotifications.categoryID],
         "inly": ["link": "messages", "kind": "message", "message_id": "c3d4e5f6-a7b8-4c9d-8e0f-1a2b3c4d5e6f", "contact_id": contact.uppercased()]]
    }

    /// Касание: контакт разобран, навигация открывает «Общение» и отдаёт чат один раз.
    func testTapOpensChat() throws {
        let tap = try XCTUnwrap(PushTap.parse(userInfo))
        XCTAssertEqual(tap.contactID, contact)
        XCTAssertEqual(tap.link, .messages)
        XCTAssertNil(tap.callID)
        let navigation = AppNavigation(isExistingInstall: true)
        navigation.openChat(contactID: contact)
        XCTAssertEqual(navigation.tab, .communication)
        XCTAssertEqual(navigation.takePendingChatID(), contact)
        XCTAssertNil(navigation.takePendingChatID(), "taken once")
    }

    /// Контакт — только UUID; категория — с полем ответа.
    func testContactIDAndCategory() {
        XCTAssertEqual(MessageNotifications.contactID(from: userInfo), contact)
        XCTAssertNil(MessageNotifications.contactID(from: ["inly": ["kind": "message", "contact_id": "not-a-uuid"]]))
        XCTAssertNil(MessageNotifications.contactID(from: ["inly": ["kind": "call", "contact_id": contact]]))
        let category = MessageNotifications.category
        XCTAssertEqual(category.identifier, "inly.message")
        XCTAssertTrue(category.actions.first is UNTextInputNotificationAction)
        XCTAssertEqual(category.actions.first?.identifier, MessageNotifications.replyActionID)
    }
}
