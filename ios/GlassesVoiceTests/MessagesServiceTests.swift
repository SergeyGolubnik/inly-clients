//
//  MessagesServiceTests.swift
//  Inly · Тесты сообщений
//
//  Что делает: сервис сообщений — отправка (id сервера вместо client_id, «не отправлено» с кодом, повтор тем же
//  client_id), лента порциями, квитанции «доставлено» и «прочитано» в открытом чате, изменить / удалить у всех /
//  реакция (откат при ошибке), канал устройства («печатает…», «в сети», «забери ленту»), разбор кадров канала.
//  Зачем: 2.0-B, Ф9 (владелец 12.10: «как в WhatsApp»; вопрос 27: платит тот, кто переводит).
//  Связи: MessagesService(+Actions), MessagesStore, FakeMessagesBackend, DeviceChannelEvent.
//

import XCTest
@testable import GlassesVoice

/// Тесты сервиса сообщений.
@MainActor
final class MessagesServiceTests: XCTestCase {
    /// Контакт переписки.
    private let contact = "5f0c1d2e-3a4b-4c5d-8e6f-7a8b9c0d1e2f"
    /// Сервер.
    private var backend: FakeMessagesBackend!
    /// Сервис.
    private var service: MessagesService!

    /// Сервис без сети на своём хранилище.
    override func setUp() async throws {
        backend = FakeMessagesBackend()
        service = MessagesService(backend: backend, store: MessagesStore(fileURL: nil))
    }

    /// Флаги сервера пришли после выхода на передний план (первая установка) — лента читается сразу (ERR-0065);
    /// в фоне — нет.
    func testActivatesWhenFeaturesArrive() async throws {
        var available = false
        service.isAvailable = { available }
        service.activate()
        try await Task.sleep(nanoseconds: 50_000_000)
        XCTAssertTrue(backend.feedCursors.isEmpty)
        available = true
        service.availabilityChanged()
        try await Task.sleep(nanoseconds: 50_000_000)
        XCTAssertFalse(backend.feedCursors.isEmpty, "лента — как только сервер разрешил сообщения")
        let before = backend.feedCursors.count
        service.deactivate()
        service.availabilityChanged()
        try await Task.sleep(nanoseconds: 50_000_000)
        XCTAssertEqual(backend.feedCursors.count, before, "в фоне флаги ленту не будят")
    }

    /// Отправка: сразу в истории «отправляется», затем id сервера; отказ — «не отправлено», повтор — тот же client_id.
    func testSendAndRetry() async throws {
        let ok = await service.send(text: "  Hello  ", to: contact)
        XCTAssertNil(ok)
        let sent = try XCTUnwrap(service.store.messages(for: contact).first)
        XCTAssertEqual(sent.text, "Hello")
        XCTAssertEqual(sent.delivery, .sent)
        XCTAssertTrue(sent.id.hasPrefix("00000000-"), "the server id replaces the client id")
        XCTAssertNil(backend.sent.first?.body["lang"], "язык в отправке не шлётся: перевода нет (ADR-025)")
        backend.sendFailure = .network("offline")
        let failure = await service.send(text: "Again", to: contact)
        XCTAssertEqual(failure, .network("offline"))
        let failed = try XCTUnwrap(service.store.messages(for: contact).last)
        XCTAssertEqual(failed.delivery, .failed)
        XCTAssertEqual(failed.failureCode, "network")
        backend.sendFailure = nil
        _ = await service.retry(messageID: failed.id, contactID: contact)
        XCTAssertEqual(backend.sent.last?.clientID, failed.clientID, "retry reuses the client id — no duplicate on the server")
        XCTAssertEqual(service.store.messages(for: contact).last?.delivery, .sent)
    }

    /// Лента порциями; новые входящие — «доставлено» (перевода в Inly нет, ADR-025).
    func testSyncAcknowledgesFeed() async {
        backend.pages = [
            MessageFeedPage(items: [FakeMessagesBackend.incoming(id: "m1", seq: 1, contactID: contact, text: "Hola")], next: 1, more: true),
            MessageFeedPage(items: [FakeMessagesBackend.incoming(id: "m2", seq: 2, contactID: contact, text: "¿Qué tal?", created: 1_760_500_010)],
                            next: 2, more: false),
        ]
        await service.sync()
        XCTAssertEqual(backend.feedCursors, [0, 1], "the feed is read page by page from the cursor")
        XCTAssertEqual(backend.acks.flatMap(\.ids), ["m1", "m2"])
        XCTAssertFalse(backend.acks.contains { $0.read }, "the chat is not open — delivered only")
        XCTAssertEqual(service.store.messages(for: contact).map(\.text), ["Hola", "¿Qué tal?"])
        XCTAssertEqual(service.store.unreadCount(for: contact), 2)
    }

    /// Открытый чат: новые сразу «прочитаны».
    func testOpenChatReadsMessages() async throws {
        service.openChatID = contact
        backend.pages = [MessageFeedPage(items: [FakeMessagesBackend.incoming(id: "m1", seq: 1, contactID: contact, text: "Hi")],
                                         next: 1, more: false)]
        await service.sync()
        XCTAssertEqual(backend.acks.last?.read, true)
        XCTAssertEqual(service.store.unreadCount(for: contact), 0)
    }

    /// Изменить и удалить у всех — только своё отправленное; реакция откатывается при ошибке сервера.
    func testEditDeleteReact() async throws {
        await service.send(text: "Helo", to: contact)
        let id = try XCTUnwrap(service.store.messages(for: contact).first?.id)
        let editFailure = await service.edit(messageID: id, contactID: contact, text: "Hello")
        XCTAssertNil(editFailure)
        XCTAssertEqual(service.store.message(id: id, contactID: contact)?.text, "Hello")
        XCTAssertNotNil(service.store.message(id: id, contactID: contact)?.editedAt)
        await service.react(messageID: id, contactID: contact, emoji: "👍")
        XCTAssertEqual(service.store.message(id: id, contactID: contact)?.reactionMine, "👍")
        await service.react(messageID: id, contactID: contact, emoji: "👍")
        XCTAssertNil(service.store.message(id: id, contactID: contact)?.reactionMine, "the same reaction again removes it")
        backend.actionFailure = .network("offline")
        await service.react(messageID: id, contactID: contact, emoji: "❤️")
        XCTAssertNil(service.store.message(id: id, contactID: contact)?.reactionMine, "rolled back after a server error")
        backend.actionFailure = nil
        let deleteFailure = await service.deleteForEveryone(messageID: id, contactID: contact)
        XCTAssertNil(deleteFailure)
        XCTAssertEqual(backend.deletions, [id])
        XCTAssertTrue(service.store.message(id: id, contactID: contact)?.deleted ?? false)
    }

    /// Канал: «печатает…» включается и выключается, «в сети» — в состояние, курсор новее — синхронизация.
    func testChannelEvents() async {
        service.handle(.typing(contactID: contact, on: true))
        XCTAssertTrue(service.isTyping(contact))
        service.handle(.typing(contactID: contact, on: false))
        XCTAssertFalse(service.isTyping(contact))
        service.handle(.hello(seq: 0, presence: [contact: PeerPresence(online: true)]))
        XCTAssertEqual(service.presence[contact]?.online, true)
        service.handle(.presence(contactID: contact, PeerPresence(online: false, lastSeenAt: Date(timeIntervalSince1970: 1_760_500_000))))
        XCTAssertEqual(service.presence[contact]?.online, false)
        XCTAssertNotNil(service.presence[contact]?.lastSeenAt)
    }

    /// Кадры канала устройства разбираются по контракту (backend/API.md «Канал устройства»).
    func testDeviceChannelEventParsing() {
        XCTAssertEqual(DeviceChannelEvent.parse(["type": "sync", "seq": 42]), .sync(seq: 42))
        XCTAssertEqual(DeviceChannelEvent.parse(["type": "typing", "contact_id": contact.uppercased(), "on": true]),
                       .typing(contactID: contact, on: true))
        XCTAssertEqual(DeviceChannelEvent.parse(["type": "hello", "seq": 7, "presence": [["contact_id": contact, "online": true, "last_seen_at": NSNull()]]]),
                       .hello(seq: 7, presence: [contact: PeerPresence(online: true)]))
        XCTAssertNil(DeviceChannelEvent.parse(["type": "pong"]))
    }

    /// Ответ из уведомления отправляет сообщение без открытия чата.
    func testReplyFromNotification() async {
        let accepted = await service.replyFromNotification(text: "On my way", contactID: contact)
        XCTAssertTrue(accepted)
        XCTAssertEqual(backend.sent.first?.text, "On my way")
        XCTAssertEqual(backend.sent.first?.contactID, contact)
    }

    /// Общий закреп из ленты (Ф9c часть 2): поле `pinned` уходит в хук; старый сервер без поля — хук молчит.
    func testFeedPinReachesTheHook() async {
        // Закрепы, пришедшие лентой.
        var pins: [(String, String, Bool)] = []
        service.onPinned = { pins.append(($0, $1, $2)) }
        let pinned = MessageFeedItem(json: ["id": "m1", "seq": 1, "contact_id": contact, "direction": "in", "text": "Hola",
                                            "created_at": 1_760_500_000, "pinned": true])!
        backend.pages = [MessageFeedPage(items: [pinned, FakeMessagesBackend.incoming(id: "m2", seq: 2, contactID: contact, text: "Hi")],
                                         next: 2, more: false)]
        await service.sync()
        XCTAssertEqual(pins.map(\.1), ["m1"], "only items that carry the field")
        XCTAssertEqual(pins.first?.2, true)
        await service.pin(messageID: "m1", pinned: false)
        XCTAssertEqual(backend.pins.map(\.pinned), [false])
    }

    /// Входящее от контакта не из списка (чат удалён у себя) — контакты обновляются сразу; от известного — нет (16.10).
    func testUnknownSenderRefreshesContacts() async {
        // Сколько раз попросили обновить контакты.
        var refreshes = 0
        service.knowsContact = { _ in false }
        service.onUnknownSender = { refreshes += 1 }
        backend.pages = [MessageFeedPage(items: [FakeMessagesBackend.incoming(id: "m1", seq: 1, contactID: contact, text: "Hola")],
                                         next: 1, more: false)]
        await service.sync()
        XCTAssertEqual(refreshes, 1, "a message from a deleted chat brings the chat back without a relaunch")
        service.knowsContact = { _ in true }
        backend.pages = [MessageFeedPage(items: [FakeMessagesBackend.incoming(id: "m2", seq: 2, contactID: contact, text: "Hola")],
                                         next: 2, more: false)]
        await service.sync()
        XCTAssertEqual(refreshes, 1, "known senders do not reload the contacts")
    }

    /// С2 · Удаление у всех: у собеседника заглушка, в истории на диске текста больше нет (H-0043).
    func test_С2_DeleteForEveryoneErasesTheTextOnDisk() async throws {
        // Папка истории теста.
        let folder = FileManager.default.temporaryDirectory.appendingPathComponent("delete-\(UUID().uuidString)")
        try FileManager.default.createDirectory(at: folder, withIntermediateDirectories: true)
        addTeardownBlock { try? FileManager.default.removeItem(at: folder) }
        // Файл истории (SQLite рядом с прежним `history.json`).
        let historyURL = folder.appendingPathComponent("history.json")
        backend = FakeMessagesBackend()
        service = MessagesService(backend: backend, store: MessagesStore(fileURL: historyURL))
        await service.send(text: "секрет", to: contact)
        let id = try XCTUnwrap(service.store.messages(for: contact).first?.id)
        let deleteFailure = await service.deleteForEveryone(messageID: id, contactID: contact)
        XCTAssertNil(deleteFailure)
        XCTAssertEqual(backend.deletions, [id])
        service.store.flush()
        // Что увидит следующий запуск.
        let reopened = MessagesStore(fileURL: historyURL)
        let stored = try XCTUnwrap(reopened.message(id: id, contactID: contact))
        XCTAssertTrue(stored.deleted, "у собеседника заглушка «удалено»")
        XCTAssertNil(stored.text, "в истории на диске текста нет")
    }

}
