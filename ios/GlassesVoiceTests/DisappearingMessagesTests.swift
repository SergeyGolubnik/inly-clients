//
//  DisappearingMessagesTests.swift
//  Inly · Тесты сообщений
//
//  Что делает: исчезающие сообщения (C-0068, ADR-075) — `dt`/`svc` в содержимом и конверте, лента (уже истёкшие и
//  неизвестный `svc` — мимо истории с квитанцией, правка срок не меняет), таймер чата, чистильщик и будильник,
//  отправка со сроком от времени сервера, сервисное без ключей собеседника, пакет истории без истёкших, таймер группы.
//  Зачем: стирают устройства, сервер раньше не стирает — ошибка здесь значит «сообщение не исчезло» или «исчезло рано».
//  Связи: DisappearingMessages, MessagesStore, MessagesService, SealedMessagesBackend, HistoryUploader/Reader,
//  GroupsService; аналог на Android — DisappearingMessagesTest.kt.
//

import XCTest
@testable import GlassesVoice

/// Тесты исчезающих сообщений.
@MainActor
final class DisappearingMessagesTests: XCTestCase {
    /// Контакт переписки.
    private let contact = "5f0c1d2e-3a4b-4c5d-8e6f-7a8b9c0d1e2f"
    /// Время сервера записей ленты фейка.
    private let created = Date(timeIntervalSince1970: 1_760_500_000)

    /// Запись ленты чужого с подменой полей после расшифровки.
    private func item(_ id: String, seq: Int, dt: Int? = nil, set: Int? = nil, skipped: Bool = false, created: Int = 1_760_500_000) -> MessageFeedItem {
        var item = FakeMessagesBackend.incoming(id: id, seq: seq, contactID: contact, text: set == nil && !skipped ? "hi" : nil, created: created)
        item.disappearS = dt
        item.disappearSet = set
        item.skipped = skipped
        return item
    }

    // MARK: - Содержимое и конверт

    /// `dt` и `svc` — под своими именами; кривой `dt` не роняет сообщение.
    func testContentFields() throws {
        let data = try JSONEncoder().encode(E2eContent(dt: 604_800, svc: "dt"))
        let json = try XCTUnwrap(JSONSerialization.jsonObject(with: data) as? [String: Any])
        XCTAssertEqual(json["dt"] as? Int, 604_800)
        XCTAssertEqual(json["svc"] as? String, "dt")
        let broken = try JSONDecoder().decode(E2eContent.self, from: Data(#"{"v":1,"text":"hi","dt":"x"}"#.utf8))
        XCTAssertEqual(broken.text, "hi")
        XCTAssertNil(broken.dt)
    }

    /// Личный чат через конверты: текст со сроком, сервисное `dt`, неизвестное `svc` — пропуск; без ключей
    /// собеседника сервисное открыто не уходит.
    func testSealedRoundTrip() async throws {
        let server = E2eEngineTests.KeyServer()
        let alice = E2eEngineTests.Device(server, "alice", 1, peer: "bob")
        let bob = E2eEngineTests.Device(server, "bob", 1, peer: "alice")
        for d in [alice, bob] { let ok = await d.engine.ready(); XCTAssertTrue(ok) }
        let outbox = FakeMessagesBackend()
        let sender = SealedMessagesBackend(inner: outbox, engine: alice.engine, secure: E2eEngineTests.Memory())
        var text = OutgoingMessage(clientID: "c1", contactID: "c-bob", text: "привет")
        text.disappearS = 86_400
        _ = try await sender.send(text)
        var service = OutgoingMessage(clientID: "c2", contactID: "c-bob", text: "")
        service.disappearSet = 0
        _ = try await sender.send(service)
        XCTAssertEqual(outbox.sent.count, 2)
        XCTAssertNotNil(outbox.sent[1].envelopes, "сервисное — только конвертом")

        // Неизвестное сервисное от будущей сборки.
        let future = await alice.engine.seal(contactID: "c-bob", Data(#"{"v":1,"svc":"zz"}"#.utf8))
        let inbox = FakeMessagesBackend()
        var items: [MessageFeedItem] = []
        for (index, envelopes) in [outbox.sent[0].envelopes, outbox.sent[1].envelopes, future].enumerated() {
            let e = try XCTUnwrap(envelopes?.first { $0.to == "peer" })
            var record = FakeMessagesBackend.incoming(id: "m\(index)", seq: index + 1, contactID: "c-alice", text: nil)
            record.envelope = E2eEnvelopeIn(type: e.type, body: e.body, senderDeviceNo: 1)
            items.append(record)
        }
        inbox.pages = [MessageFeedPage(items: items, next: 3, more: false)]
        let receiver = SealedMessagesBackend(inner: inbox, engine: bob.engine, secure: E2eEngineTests.Memory())
        let page = try await receiver.feed(since: 0, limit: 100)
        XCTAssertEqual(page.items[0].text, "привет")
        XCTAssertEqual(page.items[0].disappearS, 86_400)
        XCTAssertEqual(page.items[0].expiresAt, created.addingTimeInterval(86_400))
        XCTAssertEqual(page.items[1].disappearSet, 0, "выключить — тоже строка таймера")
        XCTAssertNil(page.items[1].text)
        XCTAssertTrue(page.items[2].skipped)

        // Собеседник без ключей: сервисное — «обновите Inly», а не пустое открытое сообщение.
        let carol = E2eEngineTests.Device(E2eEngineTests.KeyServer(), "carol", 1, peer: "dave")
        _ = await carol.engine.ready()
        let lonely = SealedMessagesBackend(inner: FakeMessagesBackend(), engine: carol.engine, secure: E2eEngineTests.Memory())
        do {
            _ = try await lonely.send(service)
            XCTFail("сервисное без ключей не уходит")
        } catch {
            XCTAssertEqual(error as? MessageFailure, .peerOutdated)
        }
    }

    // MARK: - Лента и история

    /// Уже истёкшее и неизвестное сервисное — мимо истории, id — в `dropped`; живое — со сроком от сервера.
    func testApplyDropsExpiredAndUnknown() {
        let store = MessagesStore(fileURL: nil)
        var copies: [ChatMessage] = []
        var dropped: [String] = []
        let now = created.addingTimeInterval(100)
        let fresh = store.apply([item("old", seq: 1, dt: 60), item("svc", seq: 2, skipped: true), item("live", seq: 3, dt: 86_400)],
                                next: 3, copies: &copies, now: now, dropped: &dropped)
        XCTAssertEqual(Set(dropped), ["old", "svc"])
        XCTAssertEqual(fresh.map(\.id), ["live"])
        XCTAssertEqual(store.message(id: "live", contactID: contact)?.expiresAt, created.addingTimeInterval(86_400))
        XCTAssertEqual(store.cursor, 3)
    }

    /// Правка срок не меняет: повтор записи с другим `dt` — срок прежний.
    func testEditKeepsTimer() {
        var message = ChatMessage(item: item("m1", seq: 1, dt: 86_400), contactID: contact)
        message.apply(item("m1", seq: 2, dt: 604_800))
        XCTAssertEqual(message.disappearS, 86_400)
        XCTAssertEqual(message.expiresAt, created.addingTimeInterval(86_400))
    }

    /// Таймер личного — последняя строка; очистка чата оставляет строку таймера; строка — не непрочитанное.
    func testChatTimerAndClear() {
        let store = MessagesStore(fileURL: nil)
        store.apply([item("s1", seq: 1, set: 86_400, created: 1_760_500_000), item("s2", seq: 2, set: 604_800, created: 1_760_500_100),
                     item("t", seq: 3)], next: 3)
        XCTAssertEqual(store.chatTimer(contact) { _ in 0 }, 604_800)
        XCTAssertEqual(store.unreadCount(for: contact), 1, "строка таймера непрочитанной не бывает")
        store.clear(contactID: contact)
        XCTAssertEqual(store.messages(for: contact).map(\.id), ["s2"])
        XCTAssertEqual(store.chatTimer(contact) { _ in 0 }, 604_800)
        XCTAssertEqual(store.chatTimer(GroupChat.key("g1")) { $0 == "g1" ? 86_400 : 0 }, 86_400)
        store.prune(keeping: [])
        XCTAssertTrue(store.messages(for: contact).isEmpty, "удалённый контакт — без строки")
    }

    /// Чистильщик: стирает истёкшее с файлом, снимает закреп, будильник — на ближайшее.
    func testCleanerPurgesAndAlarms() async throws {
        let folder = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString)
        let files = AttachmentFiles(directory: folder)
        let store = MessagesStore(storage: nil, files: files)
        let name = try files.write(Data([1, 2, 3]), extension: "jpg")
        var clock = created
        var waits: [TimeInterval] = []
        // Будильник «спит» до отмены: stop() в конце закрывает его (ERR-0110).
        let cleaner = DisappearingCleaner(store: store, now: { clock }, sleep: { wait in
            waits.append(wait)
            try await Task.sleep(nanoseconds: 3_600_000_000_000)
        })
        var unpinned: [String] = []
        cleaner.onPurged = { _, ids in unpinned += ids }
        var photo = ChatMessage(item: item("p", seq: 1, dt: 60), contactID: contact)
        photo.attachment = ChatAttachment(kind: .image, mime: "image/jpeg", size: 3)
        photo.attachment?.localFile = name
        store.insert(photo)
        store.insert(ChatMessage(item: item("keep", seq: 2), contactID: contact))
        cleaner.purge()
        XCTAssertEqual(store.messages(for: contact).count, 2, "ещё не истекло")
        try await Task.sleep(nanoseconds: 20_000_000)
        XCTAssertEqual(waits, [60], "будильник — на срок ближайшего")
        clock = created.addingTimeInterval(61)
        cleaner.purge()
        XCTAssertEqual(store.messages(for: contact).map(\.id), ["keep"])
        XCTAssertEqual(unpinned, ["p"])
        XCTAssertFalse(FileManager.default.fileExists(atPath: files.url(for: name).path), "файл вложения стёрт")
        XCTAssertNil(store.nextExpiry())
        cleaner.stop()
        try? FileManager.default.removeItem(at: folder)
    }

    // MARK: - Отправка

    /// Новое сообщение несёт таймер чата, срок — от времени сервера; смена таймера — сервисное, тот же — ничего.
    func testSendWithTimer() async {
        let backend = FakeMessagesBackend()
        let store = MessagesStore(fileURL: nil)
        let service = MessagesService(backend: backend, store: store, now: { Date(timeIntervalSince1970: 1) })
        defer { service.cleaner.stop() }
        await service.setDisappearTimer(contact, seconds: 86_400)
        XCTAssertEqual(backend.sent.last?.disappearSet, 86_400)
        XCTAssertEqual(service.disappearTimer(contact), 86_400)
        await service.setDisappearTimer(contact, seconds: 86_400)
        XCTAssertEqual(backend.sent.count, 1, "тот же таймер — не шлётся")
        await service.send(text: "hi", to: contact)
        XCTAssertEqual(backend.sent.last?.disappearS, 86_400)
        let sent = store.messages(for: contact).last
        XCTAssertNotNil(sent?.expiresAt, "срок — от created_at ответа сервера")
        XCTAssertEqual(sent?.disappearS, 86_400)
        // Группа: таймер — открытое поле группы, сервисное не шлётся.
        let group = GroupChat.key("g1")
        service.groupTimer = { _ in 604_800 }
        await service.setDisappearTimer(group, seconds: 0)
        XCTAssertEqual(backend.sent.count, 2)
        await service.send(text: "всем", to: group)
        XCTAssertEqual(backend.sent.last?.disappearS, 604_800)
    }

    /// Лента: уже истёкшее не попадает в историю, но квитанция уходит.
    func testSyncAcknowledgesDropped() async {
        let backend = FakeMessagesBackend()
        let store = MessagesStore(fileURL: nil)
        let service = MessagesService(backend: backend, store: store, now: { Date(timeIntervalSince1970: 1_760_600_000) })
        defer { service.cleaner.stop() }
        backend.pages = [MessageFeedPage(items: [item("gone", seq: 1, dt: 60)], next: 1, more: false)]
        await service.sync()
        XCTAssertTrue(store.messages(for: contact).isEmpty)
        XCTAssertEqual(backend.acks.flatMap(\.ids), ["gone"])
    }

    // MARK: - Перенос и копия

    /// Пакет: истёкшие не пишутся, строка таймера личного — `service`, срок — `expires_at`; приём стирает истёкшие.
    func testHistoryPackage() throws {
        let now = created.addingTimeInterval(1_000)
        var live = ChatMessage(item: item("live", seq: 1, dt: 86_400), contactID: contact)
        live.delivery = .sent
        let gone = ChatMessage(item: item("gone", seq: 2, dt: 60), contactID: contact)
        let timer = ChatMessage(item: item("svc", seq: 3, set: 86_400, created: 1_760_500_010), contactID: contact)
        let groupLine = ChatMessage(item: item("g", seq: 4, set: 86_400), contactID: GroupChat.key("g1"))
        XCTAssertTrue(HistoryUploader.packable(live, now: now))
        XCTAssertFalse(HistoryUploader.packable(gone, now: now))
        XCTAssertFalse(HistoryUploader.packable(groupLine, now: now), "строки таймера группы — локальные")

        let url = FileManager.default.temporaryDirectory.appendingPathComponent("\(UUID().uuidString).pkg")
        defer { try? FileManager.default.removeItem(at: url) }
        try HistoryUploader.write(chats: [contact: [live, gone, timer]], files: nil, to: url, now: now)
        var refs: [FileRef] = []
        let read = HistoryReader.read(url, files: nil, refs: &refs)
        XCTAssertEqual(read[contact]?.map(\.id), ["live", "svc"])
        XCTAssertEqual(read[contact]?.first?.expiresAt, created.addingTimeInterval(86_400))
        XCTAssertEqual(read[contact]?.first?.disappearS, 86_400)
        XCTAssertEqual(read[contact]?.last?.disappearSet, 86_400)
        XCTAssertNil(HistoryReader.message(["id": "x", "created_at": 1, "service": "zz"], contactID: contact), "неизвестное сервисное — мимо")

        let store = MessagesStore(fileURL: nil)
        store.importHistory([contact: [live, gone, timer]], now: now)
        XCTAssertEqual(store.messages(for: contact).map(\.id), ["live", "svc"])
    }

    /// Подписи срока и сервисной строки: своё, чужое с именем и без, неизвестный срок — днями.
    func testLabels() {
        XCTAssertEqual(DisappearTimer.label(0), L10n.Chat.disappearOff)
        XCTAssertEqual(DisappearTimer.label(DisappearTimer.week), L10n.Chat.disappearWeek)
        XCTAssertEqual(DisappearTimer.label(3 * DisappearTimer.day), "⏱ 3d")
        var line = ChatMessage(item: item("s", seq: 1, set: DisappearTimer.day), contactID: contact)
        XCTAssertEqual(DisappearTimer.serviceText(line, name: "Аня"), L10n.Chat.disappearOnPeer("Аня", L10n.Chat.disappearDay))
        XCTAssertEqual(DisappearTimer.serviceText(line, name: nil), L10n.Chat.disappearOnUnknown(L10n.Chat.disappearDay))
        line.disappearSet = 0
        XCTAssertEqual(DisappearTimer.serviceText(line, name: "Аня"), L10n.Chat.disappearOffPeer("Аня"))
        XCTAssertNil(DisappearTimer.serviceText(ChatMessage(item: item("t", seq: 2), contactID: contact), name: nil))
    }

    // MARK: - Группа

    /// Смена `disappear_s` после перечитывания группы — событие со «своим»/чужим автором; та же — тишина.
    func testGroupTimerChange() async throws {
        let server = FakeGroupsServer()
        let groups = GroupsService(backend: server, engine: nil, fileURL: nil)
        var changes: [GroupTimerChange] = []
        groups.onTimerChanged = { changes.append($0) }
        let me = "aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa"
        func group(_ seconds: Int, by: String?) -> GroupEntry {
            var g = ChatGroup(json: ["id": FakeGroupsServer.groupID, "my_member_id": me, "title": "Семья", "disappear_s": seconds,
                                     "disappear_by": by ?? NSNull()])!
            g.memberCount = 2
            return GroupEntry(group: g, members: [])
        }
        server.entry = group(0, by: nil)
        try await groups.refresh(FakeGroupsServer.groupID)
        XCTAssertTrue(changes.isEmpty, "новая группа без таймера — без строки")
        server.entry = group(86_400, by: me)
        try await groups.refresh(FakeGroupsServer.groupID)
        server.entry = group(86_400, by: me)
        try await groups.refresh(FakeGroupsServer.groupID)
        server.entry = group(0, by: "bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb")
        try await groups.refresh(FakeGroupsServer.groupID)
        XCTAssertEqual(changes.map(\.seconds), [86_400, 0])
        XCTAssertEqual(changes.map(\.mine), [true, false])
        XCTAssertEqual(groups.timer(FakeGroupsServer.groupID), 0)

        let store = MessagesStore(fileURL: nil)
        store.noteGroupTimer(changes[0], now: created)
        let line = try XCTUnwrap(store.messages(for: GroupChat.key(FakeGroupsServer.groupID)).first)
        XCTAssertTrue(line.isService && line.outgoing && !line.isUnread)
    }
}
