//
//  MessagesDurabilityTests.swift
//  Inly · Тесты сообщений
//
//  Что делает: история чатов переживает внезапное закрытие приложения — к моменту квитанции «доставлено» и
//  подтверждения «сохранил» вложение сообщение и ссылка на файл уже на диске; нечитаемый файл истории не затирается;
//  очередь «не отправлено» уходит сама после возвращения сети (C-0033, F04 С3) — по порядку написания, без дублей,
//  с остановкой на новой ошибке сети и без повтора отказов не про сеть.
//  Зачем: владелец 19.10 — в чате «Контакт Inly» на телефоне не загрузились картинка и сообщение: сервер стирает тело
//  и файл по квитанции, а история писалась с задержкой (ERR-0265).
//  Связи: MessagesService, MessagesService+Attachments, MessagesStore, AttachmentFiles, FakeMessagesBackend.
//

import XCTest
@testable import GlassesVoice

/// Тесты сохранности истории.
@MainActor
final class MessagesDurabilityTests: XCTestCase {
    /// Контакт переписки.
    private let contact = "5f0c1d2e-3a4b-4c5d-8e6f-7a8b9c0d1e2f"
    /// Второй контакт (очередь «не отправлено» идёт по всем чатам, C-0033).
    private let other = "6a1d2e3f-4b5c-4d6e-9f70-8b9cadbecfd0"
    /// Адрес канала устройства для фейкового сокета.
    private static let channelURL = URL(string: "wss://example.test/v1/ws") ?? URL(fileURLWithPath: "/")
    /// Папка теста: история и файлы вложений.
    private var folder: URL!
    /// Файл истории.
    private var historyURL: URL { folder.appendingPathComponent("history.json") }

    /// Своя временная папка.
    override func setUp() async throws {
        folder = FileManager.default.temporaryDirectory.appendingPathComponent("durability-\(UUID().uuidString)")
        try FileManager.default.createDirectory(at: folder, withIntermediateDirectories: true)
    }

    /// Папка теста удаляется.
    override func tearDown() async throws {
        try? FileManager.default.removeItem(at: folder)
    }

    /// Квитанция уходит, когда сообщение и курсор уже на диске: закрытие сразу после неё ничего не теряет.
    func testIncomingIsOnDiskBeforeAcknowledge() async throws {
        let backend = FakeMessagesBackend()
        let service = MessagesService(backend: backend, store: MessagesStore(fileURL: historyURL))
        backend.pages = [MessageFeedPage(items: [FakeMessagesBackend.incoming(id: "m1", seq: 5, contactID: contact, text: "Hola")],
                                         next: 5, more: false)]
        // Что прочитал бы телефон, закрытый в момент квитанции.
        var onDisk: MessagesStore?
        backend.onAcknowledge = { [historyURL] in onDisk = onDisk ?? MessagesStore(fileURL: historyURL) }
        await service.sync()
        XCTAssertEqual(backend.acks.count, 1)
        let reopened = try XCTUnwrap(onDisk)
        XCTAssertEqual(reopened.messages(for: contact).first?.text, "Hola")
        XCTAssertEqual(reopened.cursor, 5)
    }

    /// «Сохранил» уходит, когда ссылка на скачанный файл уже в истории на диске.
    func testDownloadedFileIsOnDiskBeforeConfirm() async throws {
        let backend = FakeMessagesBackend()
        let files = AttachmentFiles(directory: folder.appendingPathComponent("Attachments"))
        let service = MessagesService(backend: backend, store: MessagesStore(fileURL: historyURL, files: files))
        service.shouldAutoDownload = { _ in true }
        let item = try XCTUnwrap(MessageFeedItem(json: ["id": "m1", "seq": 1, "contact_id": contact, "direction": "in", "text": NSNull(),
                                                         "created_at": 1_760_500_000,
                                                         "attachment": ["id": "srv-1", "kind": "image", "mime": "image/jpeg", "size": 3,
                                                                        "width": 4, "height": 3, "available": true]]))
        backend.pages = [MessageFeedPage(items: [item], next: 1, more: false)]
        backend.files["srv-1"] = Data([1, 2, 3])
        // Что прочитал бы телефон, закрытый в момент подтверждения.
        var onDisk: MessagesStore?
        backend.onConfirm = { [historyURL] in onDisk = MessagesStore(fileURL: historyURL) }
        await service.sync()
        await service.download(messageID: "m1", contactID: contact)
        XCTAssertEqual(backend.confirmed, ["srv-1"])
        let name = try XCTUnwrap(onDisk?.message(id: "m1", contactID: contact)?.attachment?.localFile)
        XCTAssertEqual(try Data(contentsOf: files.url(for: name)), Data([1, 2, 3]))
    }

    /// Нечитаемый файл истории откладывается рядом, а не затирается пустой историей.
    func testUnreadableHistoryIsSetAside() throws {
        let broken = Data("{not json".utf8)
        try broken.write(to: historyURL)
        let store = MessagesStore(fileURL: historyURL)
        XCTAssertTrue(store.messages(for: contact).isEmpty)
        store.apply([FakeMessagesBackend.incoming(id: "m1", seq: 1, contactID: contact, text: "Hola")], next: 1)
        store.flush()
        let names = try FileManager.default.contentsOfDirectory(atPath: folder.path)
        let aside = try XCTUnwrap(names.first { $0.hasPrefix("history-unreadable-") })
        XCTAssertEqual(try Data(contentsOf: folder.appendingPathComponent(aside)), broken)
        XCTAssertEqual(MessagesStore(fileURL: historyURL).messages(for: contact).first?.text, "Hola")
    }

    // MARK: - C-0033: автоотправка после возвращения сети (F04 С3)

    /// С3: без сети три сообщения в двух чатах ждут «не отправлено», а после возвращения сети уходят сами по порядку
    /// написания с прежними `client_id`.
    func test_С3_ResendPendingSendsTheQueueInWritingOrder() async throws {
        // Сервер и часы: сообщения пишутся по порядку.
        let backend = FakeMessagesBackend()
        var now = Date(timeIntervalSince1970: 1_760_500_000)
        let service = MessagesService(backend: backend, store: MessagesStore(fileURL: nil), now: { now })
        backend.sendFailure = .network("offline")
        await service.send(text: "первое", to: contact)
        now.addTimeInterval(1)
        await service.send(text: "второе", to: other)
        now.addTimeInterval(1)
        await service.send(text: "третье", to: contact)
        // Очередь в порядке написания и ключи, с которыми она ждёт.
        let queue = (service.store.messages(for: contact) + service.store.messages(for: other))
            .sorted { ($0.createdAt, $0.id) < ($1.createdAt, $1.id) }
        let keys = queue.map(\.clientID)
        XCTAssertEqual(queue.compactMap(\.text), ["первое", "второе", "третье"])
        XCTAssertTrue(queue.allSatisfy { $0.delivery == .failed && $0.failureCode == "network" })
        // Сколько попыток было без сети.
        let attempts = backend.sent.count

        // Сеть вернулась — очередь пошла сама.
        backend.sendFailure = nil
        await service.resendPending()

        // Ушли все три по порядку написания, ключи прежние, «не отправлено» не осталось.
        let resent = Array(backend.sent.dropFirst(attempts))
        XCTAssertEqual(resent.map(\.text), ["первое", "второе", "третье"])
        XCTAssertEqual(resent.map(\.clientID), keys)
        XCTAssertTrue((service.store.messages(for: contact) + service.store.messages(for: other))
            .allSatisfy { $0.delivery == .sent })
    }

    /// С3: очередь уходит сама по открытию канала — без «Повторить» и без ручного вызова.
    func test_С3_ChannelOpenResendsTheQueue() async throws {
        let backend = FakeMessagesBackend()
        // Канал: фейковый сокет, который открывает тест.
        let transport = FakeCallTransport()
        let channel = DeviceChannel(transport: transport,
                                    ticket: { DeviceChannelTicket(url: Self.channelURL, token: "token") },
                                    delays: [0])
        var now = Date(timeIntervalSince1970: 1_760_500_000)
        let service = MessagesService(backend: backend, store: MessagesStore(fileURL: nil), channel: channel,
                                      now: { now })
        backend.sendFailure = .network("offline")
        await service.send(text: "первое", to: contact)
        now.addTimeInterval(1)
        await service.send(text: "второе", to: contact)
        let attempts = backend.sent.count

        // Сеть вернулась: канал открылся сам (сначала лента, затем очередь).
        backend.sendFailure = nil
        channel.start()
        await waitFor { transport.connects.count == 1 }
        transport.open()
        await waitFor { backend.sent.count == attempts + 2 }

        XCTAssertEqual(Array(backend.sent.dropFirst(attempts)).map(\.text), ["первое", "второе"])
        XCTAssertTrue(service.store.messages(for: contact).allSatisfy { $0.delivery == .sent })
    }

    /// После обрыва сверяем права и звонок только для открытой группы.
    func testReconnectRefreshesOpenGroupAndCall() {
        let transport = FakeCallTransport()
        let channel = DeviceChannel(transport: transport, ticket: { throw GroupFailure.network })
        let service = MessagesService(backend: FakeMessagesBackend(), store: MessagesStore(fileURL: nil), channel: channel)
        var groups: [String] = []
        var calls: [String] = []
        service.onGroupChanged = { groups.append($0) }
        service.onGroupCallRefresh = { calls.append($0) }
        service.openChatID = contact
        transport.open()
        service.openChatID = GroupChat.key("family")
        transport.open()
        service.openChatID = nil
        transport.open()
        XCTAssertEqual(groups, ["family"])
        XCTAssertEqual(calls, ["family"])
    }

    /// При ответе из CallKit чата может не быть. Если чат тот же, сверять звонок дважды не нужно.
    func testReconnectRefreshesLiveGroupEvenOutsideItsChat() {
        let transport = FakeCallTransport()
        let channel = DeviceChannel(transport: transport, ticket: { throw GroupFailure.network })
        let service = MessagesService(backend: FakeMessagesBackend(), store: MessagesStore(fileURL: nil), channel: channel)
        var calls: [String] = []
        service.currentCallGroupID = { "family" }
        service.onGroupCallRefresh = { calls.append($0) }
        transport.open()
        service.openChatID = GroupChat.key("family")
        transport.open()
        service.openChatID = GroupChat.key("friends")
        transport.open()
        XCTAssertEqual(calls, ["family", "family", "friends", "family"])
    }

    /// С3: сеть пропала снова на втором сообщении — первое ушло, второе и третье ждут, третье не отправлялось.
    func test_С3_NetworkFailureAgainStopsTheQueue() async throws {
        let backend = FakeMessagesBackend()
        var now = Date(timeIntervalSince1970: 1_760_500_000)
        let service = MessagesService(backend: backend, store: MessagesStore(fileURL: nil), now: { now })
        backend.sendFailure = .network("offline")
        await service.send(text: "первое", to: contact)
        now.addTimeInterval(1)
        await service.send(text: "второе", to: contact)
        now.addTimeInterval(1)
        await service.send(text: "третье", to: contact)
        let attempts = backend.sent.count

        // Сеть вернулась только на первое — после него пропала снова.
        backend.sendFailure = nil
        backend.onSend = { [weak backend] in
            if backend?.sent.count == attempts + 1 { backend?.sendFailure = .network("offline") }
        }
        await service.resendPending()

        // Ушло первое, второе снова «не отправлено», третье даже не пробовали.
        XCTAssertEqual(Array(backend.sent.dropFirst(attempts)).map(\.text), ["первое", "второе"])
        let messages = service.store.messages(for: contact)
        XCTAssertEqual(messages.first { $0.text == "первое" }?.delivery, .sent)
        XCTAssertEqual(messages.first { $0.text == "второе" }?.failureCode, "network")
        XCTAssertEqual(messages.first { $0.text == "третье" }?.delivery, .failed)
        XCTAssertEqual(backend.sent.filter { $0.text == "третье" }.count, 1, "третье не отправлялось повторно")
    }

    /// С3: отказ не из-за сети (блок) сам не повторяется — ждёт «Повторить».
    func test_С3_NonNetworkFailureIsNotResent() async throws {
        let backend = FakeMessagesBackend()
        let service = MessagesService(backend: backend, store: MessagesStore(fileURL: nil))
        backend.sendFailure = .peerBlocked
        await service.send(text: "блок", to: contact)
        let attempts = backend.sent.count
        XCTAssertEqual(service.store.messages(for: contact).last?.failureCode, "peer_blocked")

        // Сеть есть, но отказ не про сеть — сама очередь его не трогает.
        backend.sendFailure = nil
        await service.resendPending()

        XCTAssertEqual(backend.sent.count, attempts, "не сетевой отказ сам не повторяется")
        XCTAssertEqual(service.store.messages(for: contact).last?.delivery, .failed)
    }

    /// С3: отправленное и чужое не трогаются, двойной проход подряд не шлёт дублей.
    func test_С3_SentAndPeerMessagesSurviveTwoPasses() async throws {
        let backend = FakeMessagesBackend()
        var now = Date(timeIntervalSince1970: 1_760_500_000)
        let service = MessagesService(backend: backend, store: MessagesStore(fileURL: nil), now: { now })
        await service.send(text: "отправленное", to: contact)
        now.addTimeInterval(1)
        service.store.insert(ChatMessage(id: "peer-1", clientID: nil, contactID: contact, outgoing: false,
                                         text: "чужое", createdAt: now, delivery: .sent))
        now.addTimeInterval(1)
        backend.sendFailure = .network("offline")
        await service.send(text: "не отправлено", to: contact)
        let attempts = backend.sent.count

        // Сеть вернулась, очередь прошла дважды подряд.
        backend.sendFailure = nil
        await service.resendPending()
        await service.resendPending()

        XCTAssertEqual(Array(backend.sent.dropFirst(attempts)).map(\.text), ["не отправлено"])
        XCTAssertEqual(service.store.messages(for: contact).count, 3)
    }

    /// Ждёт условия, уступая главному потоку задачи сервиса (канал открывается своей задачей).
    private func waitFor(_ condition: () -> Bool, file: StaticString = #filePath, line: UInt = #line) async {
        for _ in 0..<2_000 {
            if condition() { return }
            await Task.yield()
        }
        XCTFail("условие не наступило", file: file, line: line)
    }
}
