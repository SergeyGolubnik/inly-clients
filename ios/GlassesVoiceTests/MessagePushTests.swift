//
//  MessagePushTests.swift
//  Inly · Тесты сообщений
//
//  Что делает: пуш «Новое сообщение» — касание открывает чат контакта (PushTap → AppNavigation), контакт из тела пуша
//  только UUID, категория уведомления с полем «Ответить».
//  Зачем: 2.0-B, Ф9 — пуш без имени и текста ведёт в нужный чат; ответ диктовкой с часов идёт через категорию.
//  Связи: PushTap, PushLink, MessageNotifications, AppNavigation.
//

import SwiftUI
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

    /// Проверяем сам экран. Правильный путь в NavigationStack ещё не гарантирует смену @State-модели чата.
    func testVisibleGroupChangesOnNotificationAndRedial() async throws {
        let container = AppContainer.preview()
        let scene = try XCTUnwrap(UIApplication.shared.connectedScenes.compactMap { $0 as? UIWindowScene }.first)
        let window = UIWindow(windowScene: scene)
        window.rootViewController = UIHostingController(rootView: CommunicationScreen(container: container).environment(container))
        window.isHidden = false
        defer { window.isHidden = true }

        let first = GroupChat.key(UUID().uuidString)
        let second = UUID().uuidString
        container.navigation.openChat(contactID: first)
        try await waitForChat(first, in: container)
        let fields = ["kind": "group_call_missed", "group_id": second, "call_id": UUID().uuidString]
        container.notices.handleGroupTap(["inly": fields], action: UNNotificationDefaultActionIdentifier)
        try await waitForChat(GroupChat.key(second), in: container)
        container.navigation.openCall(contactID: first)
        try await waitForChat(first, in: container)
        XCTAssertFalse(container.groupCalls.manager.busy)
    }

    /// Открытый чат выставляет свою метку в сервисе сообщений при появлении.
    private func waitForChat(_ id: String, in container: AppContainer) async throws {
        let deadline = ContinuousClock.now + .seconds(3)
        while container.messages.openChatID != id, ContinuousClock.now < deadline {
            try await Task.sleep(for: .milliseconds(30))
        }
        XCTAssertEqual(container.messages.openChatID, id)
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
