//
//  ShoppingTests.swift
//  Inly · Тесты сообщений
//
//  Что делает: проверяет слияние изменений, сохранение очереди, скрытие из ленты и защищённую доставку покупок.
//  Зачем: внесённые в магазине правки должны пережить перезапуск и появиться на остальных устройствах семьи.
//  Связи: ShoppingList, MessagesService, SealedMessagesBackend, HistoryUploader и HistoryReader, ADR-098.
//

import XCTest
@testable import GlassesVoice

/// Общий список покупок без сети и после синхронизации.
@MainActor
final class ShoppingTests: XCTestCase {
    /// Тестовая группа.
    private let group = "11111111-1111-1111-1111-111111111111"
    /// Ключ её чата.
    private var chat: String { GroupChat.key(group) }

    /// Локальная запись операции после доставки.
    private func row(_ change: ShoppingChange) -> ChatMessage {
        ChatMessage(id: change.op, clientID: nil, contactID: chat, outgoing: false, createdAt: Date(), shop: change)
    }

    /// Два поля изменены одновременно. Правка без создания не видна, удалённое не возвращается.
    func testReorderedChangesAreIdempotentAndRemovalWins() throws {
        let add = row(.add("Milk"))
        let item = try XCTUnwrap(ShoppingList.from([add]).items.first)
        let rename = row(item.rename("Milk 2 L"))
        let check = row(item.check(true))
        XCTAssertTrue(ShoppingList.from([rename, check]).items.isEmpty)
        let list = ShoppingList.from([add, rename, check])
        XCTAssertEqual(list, ShoppingList.from([check, rename, add, check]))
        XCTAssertEqual(list.items.first?.name, "Milk 2 L")
        XCTAssertEqual(list.items.first?.bought, true)
        let changed = try XCTUnwrap(list.items.first)
        XCTAssertEqual(ShoppingList.from([row(changed.check(false)), add, rename, check]).items.first?.bought, false)
        XCTAssertTrue(ShoppingList.from([row(item.remove()), row(changed.rename("Milk 3 L")), add]).items.isEmpty)
        let store = MessagesStore(fileURL: nil)
        store.importHistory([chat: [add, rename, check, row(changed.remove())]])
        store.importHistory([chat: [add]])
        XCTAssertEqual(store.messages(for: chat).map { $0.shop?.removed }, [true])
    }

    /// После переполнения ленты покупка остаётся, и её отметка не вытесняет обычные сообщения.
    func testShoppingSurvivesHistoryLimit() throws {
        let store = MessagesStore(fileURL: nil)
        let creation = row(.add("Milk"))
        let item = try XCTUnwrap(ShoppingList.from([creation]).items.first)
        store.insert(creation)
        for index in 0...MessagesTuning.maxMessagesPerChat {
            store.insert(ChatMessage(id: "m\(index)", contactID: chat, outgoing: true, text: "hi", createdAt: Date()))
        }
        store.insert(row(item.check(true)))
        let rows = store.messages(for: chat)
        XCTAssertEqual(ShoppingList.from(rows).items.first?.bought, true)
        XCTAssertEqual(rows.filter { $0.shop == nil }.count, MessagesTuning.maxMessagesPerChat)
        XCTAssertNil(store.message(id: "m0", contactID: chat))
        XCTAssertNotNil(store.message(id: "m1", contactID: chat))
    }

    /// Единый формат из groups.md, ограничение по UTF-16 и защита от смешанных действий.
    func testFormatAndBounds() throws {
        let json = """
        {"g":"\(group)","svc":"shopping","shop":{"id":"73e06256-7eaa-494b-9a26-137a15cec480",
        "op":"63fc7fea-53be-4b13-90f4-4b870ba18cab","rev":1,"name":"Молоко 2 л"}}
        """
        let content = try JSONDecoder().decode(E2eContent.self, from: Data(json.utf8))
        var add = try XCTUnwrap(content.shop)
        XCTAssertEqual(add.name, "Молоко 2 л")
        add.bought = false
        XCTAssertNil(add.normalized)
        XCTAssertNil(ShoppingChange.add("  ").normalized)
        XCTAssertNil(ShoppingChange.add(String(repeating: "🍐", count: 61)).normalized)
        XCTAssertNotNil(ShoppingChange.add(String(repeating: "🍐", count: 60)).normalized)
        let malformed = json.replacingOccurrences(of: "\"rev\":1", with: "\"rev\":0")
        XCTAssertNil(try JSONDecoder().decode(E2eContent.self, from: Data(malformed.utf8)).shop)
    }

    /// Имитируем обрыв между сохранением и ответом сервера. Готовое передаётся при привязке без черновиков.
    func testRestartRetriesTheSameOperationAndTransfersHistory() async throws {
        let folder = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString)
        let url = folder.appendingPathComponent("history.json")
        defer { try? FileManager.default.removeItem(at: folder) }
        let original = MessagesStore(fileURL: url)
        original.setDraft("keep", for: chat)
        original.insert(ChatMessage(id: "old", contactID: chat, outgoing: false, text: "Hello", createdAt: Date()))
        let offline = FakeMessagesBackend()
        offline.sendFailure = .network("offline")
        let writer = MessagesService(backend: offline, store: original)
        defer { writer.cleaner.stop() }
        await writer.changeShopping(.add("Milk"), to: "personal")
        XCTAssertTrue(offline.sent.isEmpty)
        await writer.changeShopping(.add("Milk"), to: chat)
        let attempt = try XCTUnwrap(offline.sent.first)
        XCTAssertEqual(attempt.body["silent"] as? Bool, true)
        XCTAssertNil(attempt.body["text"])
        XCTAssertNil(attempt.body["shop"])
        XCTAssertTrue(ShoppingList.from(original.messages(for: chat)).pending)
        XCTAssertEqual(ShoppingList.from(original.messages(for: chat)).failedIDs, [attempt.clientID])
        original.update(id: attempt.clientID, contactID: chat) { $0.delivery = .sending; $0.failureCode = nil }
        original.flush()
        let reopened = MessagesStore(fileURL: url)
        let backend = FakeMessagesBackend()
        let service = MessagesService(backend: backend, store: reopened)
        defer { service.cleaner.stop() }
        XCTAssertEqual(reopened.lastMessage(for: chat)?.text, "Hello")
        XCTAssertEqual(reopened.draft(for: chat), "keep")
        let queued = try XCTUnwrap(reopened.message(id: attempt.clientID, contactID: chat))
        XCTAssertFalse(HistoryUploader.packable(queued, now: Date()))
        await service.resendPending()
        XCTAssertEqual(backend.sent.first?.clientID, attempt.clientID)
        XCTAssertEqual(backend.sent.first?.shop, attempt.shop)
        let after = reopened.messages(for: chat)
        XCTAssertFalse(ShoppingList.from(after).pending)
        let packet = folder.appendingPathComponent("package")
        try HistoryUploader.write(chats: [chat: after], files: nil, to: packet)
        var refs: [FileRef] = []
        let imported = HistoryReader.read(packet, files: nil, refs: &refs)
        XCTAssertEqual(ShoppingList.from(imported[chat] ?? []), ShoppingList.from(after))
        XCTAssertNil(HistoryReader.message(HistoryUploader.json(queued), contactID: "personal"))
    }

    /// Состав группы для проверки привязанного устройства.
    private func directory(_ me: String, _ peer: String, channel: Bool = false) -> GroupsService {
        let server = GroupSealedTests.Groups()
        var value = ChatGroup(id: group, title: "Family", photoVersion: nil, myRole: .member, myMemberID: me,
                              joinApproval: true, muted: false, memberCount: 2, createdAt: Date())
        value.kind = channel ? .channel : .group
        server.view = GroupEntry(group: value, members: [
            GroupMember(memberID: me, role: .member, contactID: nil, me: true, avatarVersion: nil, devices: [1, 2]),
            GroupMember(memberID: peer, role: .owner, contactID: "contact", me: false, avatarVersion: nil, devices: [1]),
        ])
        return GroupsService(backend: server, engine: nil, fileURL: nil)
    }

    /// Реальные конверты libsignal от привязанного устройства приходят на свой и чужой телефон.
    func testLinkedSenderSealsForPhoneAndPeerWithoutBubbles() async throws {
        let server = E2eEngineTests.KeyServer()
        let desktop = E2eEngineTests.Device(server, "alice", 2, peer: "bob")
        let phone = E2eEngineTests.Device(server, "alice", 1, peer: "bob")
        let peer = E2eEngineTests.Device(server, "bob", 1, peer: "alice")
        for device in [desktop, phone, peer] { _ = await device.engine.ready() }
        let outbox = FakeMessagesBackend()
        let sender = SealedMessagesBackend(inner: outbox, engine: desktop.engine, secure: desktop.memory)
        sender.groups = directory("a", "b")
        let change = ShoppingChange.add("Milk")
        _ = try await sender.send(OutgoingMessage(clientID: change.op, contactID: chat, text: "", shop: change))
        let request = try XCTUnwrap(outbox.sent.first)
        XCTAssertEqual(request.body["silent"] as? Bool, true)
        XCTAssertNil(request.body["text"])
        XCTAssertNil(request.body["shop"])
        XCTAssertEqual(request.envelopes?.count, 2)
        for (device, target) in [(phone, "self"), (peer, "member")] {
            let envelope = try XCTUnwrap(request.envelopes?.first { $0.to == target })
            let json: [String: Any] = ["id": "m1", "seq": 1, "group_id": group, "sender_member_id": "a",
                                       "direction": target == "self" ? "out" : "in", "created_at": 1,
                                       "envelope": ["type": envelope.type, "body": envelope.body, "sender_device_no": 2]]
            let inbox = FakeMessagesBackend()
            inbox.pages = [MessageFeedPage(items: [try XCTUnwrap(MessageFeedItem(json: json))], next: 1, more: false)]
            let receiver = SealedMessagesBackend(inner: inbox, engine: device.engine, secure: device.memory)
            receiver.groups = target == "self" ? directory("a", "b") : directory("b", "a")
            let store = MessagesStore(fileURL: nil)
            let service = MessagesService(backend: receiver, store: store)
            defer { service.cleaner.stop() }
            await service.sync()
            let rows = store.messages(for: chat)
            XCTAssertEqual(rows.first?.shop, change)
            XCTAssertEqual(ShoppingList.from(rows).items.first?.name, "Milk")
            XCTAssertEqual(inbox.acks.first?.ids, ["m1"])
            XCTAssertEqual(store.unreadCount(for: chat), 0)
            XCTAssertNil(store.lastMessage(for: chat))
            XCTAssertTrue(ChatTimelineBuilder.matching(rows, query: "Milk").isEmpty)
            XCTAssertTrue(ChatTimelineBuilder.entries(messages: rows, calls: [], peerName: "A", firstUnreadID: nil, isGroup: true).isEmpty)
            // Тот же конверт в чужой группе не должен ни изменить список, ни создать заглушку в ленте.
            let foreign = UUID().uuidString.lowercased()
            var forged = json
            forged["group_id"] = foreign
            forged["id"] = "m2"
            forged["seq"] = 2
            inbox.pages = [MessageFeedPage(items: [try XCTUnwrap(MessageFeedItem(json: forged))], next: 2, more: false)]
            await service.sync()
            XCTAssertTrue(store.messages(for: GroupChat.key(foreign)).isEmpty)
        }
    }

    /// Вход открыт только в обычной группе с доступом к отправке.
    func testGroupMenuAndLiveModel() async throws {
        let suite = UUID().uuidString
        let defaults = try XCTUnwrap(UserDefaults(suiteName: suite))
        defer { defaults.removePersistentDomain(forName: suite) }
        let communication = CommunicationService(backend: FakeCommunicationBackend(), store: ContactsStore(defaults: defaults))
        let service = MessagesService(backend: FakeMessagesBackend(), store: MessagesStore(fileURL: nil))
        defer { service.cleaner.stop() }
        let groups = directory("a", "b")
        try await groups.refresh()
        let model = ContactChatViewModel(contactID: chat, service: communication, messages: service, groups: groups)
        XCTAssertTrue(model.canShop)
        await model.changeShopping(.add("Milk"))
        XCTAssertEqual(model.shoppingList.items.first?.name, "Milk")
        let channel = directory("a", "b", channel: true)
        try await channel.refresh()
        XCTAssertFalse(ContactChatViewModel(contactID: chat, service: communication, messages: service, groups: channel).canShop)
        XCTAssertFalse(ContactChatViewModel(contactID: "personal", service: communication, messages: service, groups: groups).canShop)
    }
}
