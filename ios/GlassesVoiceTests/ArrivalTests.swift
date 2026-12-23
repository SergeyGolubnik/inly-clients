//
//  ArrivalTests.swift
//  Inly · Тесты сообщений
//
//  Что делает: проверяет восстановление очереди, сохранность черновика и запрет отправки без ключей.
//  Зачем: отсутствие связи при нажатии нельзя принять за доставку.
//  Связи: MessagesStore, MessagesService, SealedMessagesBackend, F33.
//

import XCTest
@testable import GlassesVoice

/// Локальные сообщения о прибытии.
@MainActor
final class ArrivalTests: XCTestCase {
    /// Перезапуск во время запроса и после его завершения не создаёт вторую фразу.
    func testRestartKeepsIdTimeAndDraft() async throws {
        let folder = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString)
        let url = folder.appendingPathComponent("history.json")
        defer { try? FileManager.default.removeItem(at: folder) }
        let original = MessagesStore(fileURL: url)
        original.setDraft("keep", for: "family")
        let backend = FakeMessagesBackend()
        backend.sendFailure = .network("offline")
        let writer = MessagesService(backend: backend, store: original)
        defer { writer.cleaner.stop() }
        await writer.sendArrival(text: "Home", to: "family")
        let attempt = try XCTUnwrap(backend.sent.first)
        XCTAssertTrue(attempt.text.hasPrefix("Home · "))
        XCTAssertNil(attempt.body["text"])
        XCTAssertNil(attempt.body["arrival"])
        XCTAssertNil(attempt.deliverAt)
        XCTAssertFalse(attempt.silent)
        XCTAssertEqual(MessagesStore(fileURL: url).lastMessage(for: "family")?.failureCode, "network")
        original.update(id: attempt.clientID, contactID: "family") { $0.delivery = .sending; $0.failureCode = nil }
        original.flush()
        let reopened = MessagesStore(fileURL: url)
        backend.sendFailure = nil
        let reader = MessagesService(backend: backend, store: reopened)
        defer { reader.cleaner.stop() }
        await reader.resendPending()
        await reader.resendPending()
        XCTAssertEqual(backend.sent, [attempt, attempt])
        XCTAssertEqual(reopened.draft(for: "family"), "keep")
        XCTAssertEqual(reopened.messages(for: "family").count, 1)
        XCTAssertTrue(reopened.messages(for: "other").isEmpty)
        let saved = MessagesStore(fileURL: url).lastMessage(for: "family")
        XCTAssertEqual(saved?.arrival, true)
        XCTAssertEqual(saved?.delivery, .sent)
        XCTAssertEqual(saved?.arrivalMark?.phrase, "Home")
        XCTAssertEqual(saved?.arrivalMark?.isValid, true)
    }

    /// Отсутствие ключей не разрешает открытый запрос. После публикации ключей можно повторить вручную.
    func testNoPlaintextFallback() async throws {
        let server = E2eEngineTests.KeyServer()
        let alice = E2eEngineTests.Device(server, "alice", 1, peer: "bob")
        let bob = E2eEngineTests.Device(server, "bob", 1, peer: "alice")
        let transport = FakeMessagesBackend()
        let sealed = SealedMessagesBackend(inner: transport, engine: alice.engine, secure: alice.memory)
        let store = MessagesStore(fileURL: nil)
        let service = MessagesService(backend: sealed, store: store)
        defer { service.cleaner.stop() }
        let failure = await service.sendArrival(text: "Home", to: "bob")
        XCTAssertNotNil(failure)
        XCTAssertTrue(transport.sent.isEmpty)
        let queued = try XCTUnwrap(store.lastMessage(for: "bob"))
        _ = await bob.engine.ready()
        await service.retry(messageID: queued.id, contactID: "bob")
        let sent = try XCTUnwrap(transport.sent.first)
        XCTAssertEqual(sent.clientID, queued.clientID)
        XCTAssertNil(sent.body["text"])
        XCTAssertEqual(sent.envelopes?.first?.to, "peer")
        server.enabled = false
        alice.engine.recheck()
        let accepted = try XCTUnwrap(store.lastMessage(for: "bob"))
        let edit = await service.edit(messageID: accepted.id, contactID: "bob", text: "Updated")
        // Отметка — о моменте: её не правят, и наружу ничего не уходит (C-0121).
        XCTAssertNil(edit)
        XCTAssertTrue(transport.edits.isEmpty)
        XCTAssertTrue(transport.sealedEdits.isEmpty)
        XCTAssertTrue(store.lastMessage(for: "bob")?.text?.hasPrefix("Home") == true)
    }
}
