//
//  MessagesStoreTests.swift
//  Inly · Тесты сообщений
//
//  Что делает: история сообщений на телефоне — разбор фикстуры ленты `messages.feed`, новое входящее, своё по
//  `client_id`, изменённое чужое, удалённое без текста, непрочитанные и «прочитано», черновики,
//  запись на диск и чтение обратно.
//  Зачем: 2.0-B, Ф9 — сервер хранит тело только до доставки, история живёт только здесь (ADR-0027, 11b).
//  Связи: MessagesStore, MessageFeedItem, ChatMessage+Feed, FakeMessagesBackend (записи ленты).
//

import XCTest
@testable import GlassesVoice

/// Тесты истории сообщений.
@MainActor
final class MessagesStoreTests: XCTestCase {
    /// Контакт переписки.
    private let contact = "9a8b7c6d-5e4f-4a3b-8c2d-1e0f9a8b7c6d"

    /// Запись фикстуры `messages.feed` из backend/API.md разбирается полностью; `src_lang`/`dst_lang` старых
    /// сборок сервера не читаются (ADR-025).
    func testFeedFixtureParses() throws {
        let json = """
        { "id": "c3d4e5f6-a7b8-4c9d-8e0f-1a2b3c4d5e6f", "seq": 42, "contact_id": "9a8b7c6d-5e4f-4a3b-8c2d-1e0f9a8b7c6d", "direction": "in", "client_id": null, "text": "Привет! Как дела?", "src_lang": "ru", "dst_lang": "en", "reply_to": null, "forwarded": false, "created_at": 1760500000, "edited_at": null, "deleted": false, "delivered_at": null, "read_at": null, "reactions": { "mine": null, "peer": null } }
        """
        let object = try JSONSerialization.jsonObject(with: Data(json.utf8))
        let item = try XCTUnwrap(MessageFeedItem(json: object))
        XCTAssertEqual(item.seq, 42)
        XCTAssertEqual(item.contactID, contact)
        XCTAssertFalse(item.outgoing)
        XCTAssertEqual(item.text, "Привет! Как дела?")
        XCTAssertEqual(item.createdAt, Date(timeIntervalSince1970: 1_760_500_000))
        XCTAssertNil(item.editedAt)
        XCTAssertNil(MessageFeedItem(json: ["id": "x"]), "no seq — not a feed record")
    }

    /// Новое входящее — непрочитанное; своё сливается по client_id; курсор растёт.
    func testApplyIncomingAndOwn() {
        let store = MessagesStore(fileURL: nil)
        store.insert(ChatMessage(id: "local-1", clientID: "local-1", contactID: contact, outgoing: true, text: "Hi", createdAt: Date(),
                                 delivery: .sending))
        let fresh = store.apply([
            FakeMessagesBackend.incoming(id: "m1", seq: 10, contactID: contact, text: "Hola"),
            FakeMessagesBackend.outgoing(id: "s1", clientID: "local-1", seq: 11, contactID: contact, delivered: 1_760_500_100),
        ], next: 11)
        XCTAssertEqual(fresh.map(\.id), ["m1"], "only new incoming messages are fresh")
        XCTAssertEqual(store.cursor, 11)
        XCTAssertEqual(store.unreadCount(for: contact), 1)
        let own = store.message(id: "s1", contactID: contact)
        XCTAssertEqual(own?.text, "Hi", "own text stays on the phone (the server never returns it)")
        XCTAssertEqual(own?.delivery, .sent)
        XCTAssertNotNil(own?.deliveredAt)
        XCTAssertEqual(own?.reactionPeer, "👍")
        XCTAssertEqual(store.messages(for: contact).count, 2)
    }

    /// Изменённое чужое — новый текст; удалённое у всех — без текста.
    func testEditedAndDeleted() {
        let store = MessagesStore(fileURL: nil)
        store.apply([FakeMessagesBackend.incoming(id: "m1", seq: 1, contactID: contact, text: "Hola")], next: 1)
        store.apply([FakeMessagesBackend.incoming(id: "m1", seq: 2, contactID: contact, text: "Hola amigo", edited: 1_760_500_500)], next: 2)
        var message = store.message(id: "m1", contactID: contact)
        XCTAssertEqual(message?.text, "Hola amigo")
        XCTAssertNotNil(message?.editedAt)
        store.apply([FakeMessagesBackend.incoming(id: "m1", seq: 3, contactID: contact, text: nil, deleted: true)], next: 3)
        message = store.message(id: "m1", contactID: contact)
        XCTAssertTrue(message?.deleted ?? false)
        XCTAssertNil(message?.displayText)
        XCTAssertEqual(store.unreadCount(for: contact), 0, "a deleted message is not unread")
    }

    /// Лента нового телефона пришла раньше пакета — без текста: пакет дополняет тело, с телом — не трогает (C-0066).
    func testImportFillsBodyOfFeedMessageWithoutText() {
        let store = MessagesStore(fileURL: nil)
        store.apply([FakeMessagesBackend.incoming(id: "m1", seq: 1, contactID: contact, text: nil),
                     FakeMessagesBackend.incoming(id: "m2", seq: 2, contactID: contact, text: "from feed")], next: 2)
        let copy1 = ChatMessage(id: "m1", clientID: nil, contactID: contact, outgoing: false, text: "from package", replyTo: nil, forwarded: false, createdAt: Date())
        let copy2 = ChatMessage(id: "m2", clientID: nil, contactID: contact, outgoing: false, text: "old", replyTo: nil, forwarded: false, createdAt: Date())
        store.importHistory([contact: [copy1, copy2]])
        XCTAssertEqual(store.message(id: "m1", contactID: contact)?.text, "from package")
        XCTAssertEqual(store.message(id: "m2", contactID: contact)?.text, "from feed", "a message with a body is kept")
        XCTAssertEqual(store.messages(for: contact).count, 2)
    }

    /// «Прочитано» возвращает id для квитанции один раз; черновик пустой — удалён.
    func testMarkReadAndDrafts() {
        let store = MessagesStore(fileURL: nil)
        store.apply([FakeMessagesBackend.incoming(id: "m1", seq: 1, contactID: contact, text: "a"),
                     FakeMessagesBackend.incoming(id: "m2", seq: 2, contactID: contact, text: "b", created: 1_760_500_010)], next: 2)
        XCTAssertEqual(store.markRead(contactID: contact), ["m1", "m2"])
        XCTAssertEqual(store.markRead(contactID: contact), [], "already read — nothing to acknowledge")
        store.setDraft("draft", for: contact)
        XCTAssertEqual(store.draft(for: contact), "draft")
        store.setDraft("   ", for: contact)
        XCTAssertEqual(store.draft(for: contact), "")
    }

    /// История пишется на диск и читается обратно; «Удалить мои данные» стирает всё.
    func testPersistence() throws {
        let url = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString).appendingPathComponent("history.json")
        defer { try? FileManager.default.removeItem(at: url.deletingLastPathComponent()) }
        let store = MessagesStore(fileURL: url)
        store.apply([FakeMessagesBackend.incoming(id: "m1", seq: 7, contactID: contact, text: "Hola")], next: 7)
        store.flush()
        let reopened = MessagesStore(fileURL: url)
        XCTAssertEqual(reopened.cursor, 7)
        XCTAssertEqual(reopened.messages(for: contact).first?.text, "Hola")
        reopened.eraseAll()
        XCTAssertEqual(reopened.cursor, 0)
        XCTAssertTrue(reopened.messages(for: contact).isEmpty)
    }
}
