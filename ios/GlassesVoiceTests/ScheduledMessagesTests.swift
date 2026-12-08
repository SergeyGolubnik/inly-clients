//
//  ScheduledMessagesTests.swift
//  Inly · Тесты сообщений
//
//  Что делает: отложенные сообщения (C-0069, ADR-076) — `deliver_at` в запросе и разборе, до доставки своё
//  «Запланировано» и не исчезает, доставка по ленте ставит время сервера и запускает срок, перенос и «отправить сейчас»,
//  повтор отложенного в прошлом уходит сразу, коды отказов.
//  Зачем: отложенное, ушедшее раньше времени или исчезнувшее до отправки, — заметная ошибка для человека.
//  Связи: MessagesService+Actions, ChatMessage+Feed, MessageFeedItem, OutgoingMessage; аналог на Android —
//  ScheduledMessagesTest.kt.
//

import XCTest
@testable import GlassesVoice

/// Тесты отложенных сообщений.
@MainActor
final class ScheduledMessagesTests: XCTestCase {
    /// Контакт переписки.
    private let contact = "5f0c1d2e-3a4b-4c5d-8e6f-7a8b9c0d1e2f"
    /// «Сейчас» сервиса.
    private let now = Date(timeIntervalSince1970: 1_760_600_000)

    /// Запрос несёт `deliver_at` секундами; ответ и лента разбирают его; чужое `deliver_at` не берётся.
    func testWireFields() {
        var message = OutgoingMessage(clientID: "c1", contactID: contact, text: "hi")
        message.deliverAt = Date(timeIntervalSince1970: 1_760_603_600)
        XCTAssertEqual(message.body["deliver_at"] as? Int, 1_760_603_600)
        XCTAssertEqual(SentMessage(json: ["id": "A", "deliver_at": 5])?.deliverAt, Date(timeIntervalSince1970: 5))
        let mine = MessageFeedItem(json: ["id": "m", "seq": 1, "direction": "out", "created_at": 1, "deliver_at": 9])
        XCTAssertEqual(mine?.deliverAt, Date(timeIntervalSince1970: 9))
        let theirs = MessageFeedItem(json: ["id": "m", "seq": 1, "direction": "in", "created_at": 1, "deliver_at": 9])
        XCTAssertNil(theirs?.deliverAt)
    }

    /// Отложенное: в запросе время, до доставки «Запланировано» без срока; доставка по ленте — время сервера и срок.
    func testScheduledThenDelivered() async throws {
        let backend = FakeMessagesBackend()
        let store = MessagesStore(fileURL: nil)
        let service = MessagesService(backend: backend, store: store, now: { self.now })
        defer { service.cleaner.stop() }
        await service.setDisappearTimer(contact, seconds: 86_400)
        let at = now.addingTimeInterval(3_600)
        let failure = await service.send(text: "С днём рождения!", to: contact, deliverAt: at)
        XCTAssertNil(failure)
        XCTAssertEqual(backend.sent.last?.deliverAt, at)
        let scheduled = try XCTUnwrap(store.messages(for: contact).last)
        XCTAssertTrue(scheduled.isScheduled)
        XCTAssertNil(scheduled.expiresAt, "до доставки срок не идёт")

        // Сервер доставил: запись ленты без deliver_at, created_at — время доставки.
        let delivered = MessageFeedItem(json: ["id": scheduled.id, "seq": 500, "contact_id": contact, "direction": "out",
                                               "client_id": scheduled.clientID ?? "", "created_at": Int(at.timeIntervalSince1970),
                                               "deleted": false, "reactions": [:] as [String: Any]])!
        backend.pages = [MessageFeedPage(items: [delivered], next: 500, more: false)]
        await service.sync()
        let sent = try XCTUnwrap(store.message(id: scheduled.id, contactID: contact))
        XCTAssertFalse(sent.isScheduled)
        XCTAssertEqual(sent.createdAt, at)
        XCTAssertEqual(sent.expiresAt, at.addingTimeInterval(86_400))
    }

    /// Перенос и «отправить сейчас»; отправленное не переносится.
    func testRescheduleAndSendNow() async throws {
        let backend = FakeMessagesBackend()
        let store = MessagesStore(fileURL: nil)
        let service = MessagesService(backend: backend, store: store, now: { self.now })
        defer { service.cleaner.stop() }
        await service.send(text: "позже", to: contact, deliverAt: now.addingTimeInterval(3_600))
        let id = try XCTUnwrap(store.messages(for: contact).last?.id)
        let later = now.addingTimeInterval(7_200)
        let moved = await service.reschedule(messageID: id, contactID: contact, deliverAt: later)
        XCTAssertNil(moved)
        XCTAssertEqual(store.message(id: id, contactID: contact)?.deliverAt, later)
        let sentNow = await service.reschedule(messageID: id, contactID: contact, deliverAt: nil)
        XCTAssertNil(sentNow)
        XCTAssertFalse(store.message(id: id, contactID: contact)?.isScheduled ?? true)
        XCTAssertEqual(store.message(id: id, contactID: contact)?.createdAt, Date(timeIntervalSince1970: 1_760_700_000))
        let again = await service.reschedule(messageID: id, contactID: contact, deliverAt: later)
        XCTAssertEqual(again, .notFound)
    }

    /// Отказ `bad_deliver_at` — свой код; повтор, когда время уже подошло, уходит без `deliver_at`.
    func testFailureAndLateRetry() async throws {
        let backend = FakeMessagesBackend()
        let store = MessagesStore(fileURL: nil)
        let service = MessagesService(backend: backend, store: store, now: { self.now })
        defer { service.cleaner.stop() }
        XCTAssertEqual(MessageFailure.from(status: 400, code: "bad_deliver_at"), .badDeliverAt)
        XCTAssertEqual(MessageFailure.from(status: 409, code: "already_delivered").code, "already_delivered")
        backend.sendFailure = .network("offline")
        await service.send(text: "x", to: contact, deliverAt: now.addingTimeInterval(30))
        let failed = try XCTUnwrap(store.messages(for: contact).last)
        backend.sendFailure = nil
        await service.retry(messageID: failed.id, contactID: contact)
        XCTAssertNil(backend.sent.last?.deliverAt, "ближе минуты — сразу")
        XCTAssertFalse(store.messages(for: contact).last?.isScheduled ?? true)
    }
}
