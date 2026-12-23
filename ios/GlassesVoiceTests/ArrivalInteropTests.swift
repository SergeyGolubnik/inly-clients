//
//  ArrivalInteropTests.swift
//  Inly · Тесты сообщений
//
//  Что делает: проверяет личное и два групповых сообщения с Android и связанным десктопом на loopback.
//  Зачем: подтвердить расшифровку, адресацию, квитанции и отсутствие дублей с настоящим libsignal.
//  Связи: C-0113, scripts/check-arrival.sh, DesktopGroupsLiveTest.arrivalWithIOS.
//

import XCTest
@testable import GlassesVoice

/// Даже перенаправление не должно вывести тест за пределы loopback.
private final class ArrivalNoRedirect: NSObject, URLSessionTaskDelegate {
    /// Запрещены любые перенаправления, в том числе при регистрации.
    func urlSession(_ session: URLSession, task: URLSessionTask, willPerformHTTPRedirection response: HTTPURLResponse,
                    newRequest request: URLRequest, completionHandler: @escaping (URLRequest?) -> Void) {
        completionHandler(nil)
    }
}

/// Точки двигает тест.
private final class InteropPoints: LocationSource {
    /// Разрешено.
    func access() -> LocationAccess { .precise }
    /// Включена.
    func isEnabled() async -> Bool { true }
    /// Разрешено.
    func request() async -> LocationAccess { .precise }
    /// Своих точек нет.
    func fixes(background: Bool) -> AsyncStream<LocationFix> { AsyncStream { $0.finish() } }
}

/// Отдельная учётная запись симулятора, контакты и история только для этого теста.
@MainActor
final class ArrivalInteropTests: XCTestCase {
    /// Привязанный десктоп получает копию личного сообщения и отвечает в группе после Android.
    func testArrivalWithJVM() async throws {
        #if targetEnvironment(simulator)
        let config = URLSessionConfiguration.ephemeral
        config.urlCache = nil
        config.connectionProxyDictionary = [:]
        config.timeoutIntervalForResource = 10
        let session = URLSession(configuration: config, delegate: ArrivalNoRedirect(), delegateQueue: nil)
        defer { session.invalidateAndCancel() }
        let code = try await invite(session)
        let prefix = "arrival.\(UUID().uuidString)"
        let identity = DeviceIdentity(keys: .init(deviceId: prefix + ".id", token: prefix + ".token", key: prefix + ".key"))
        defer { identity.forget() }
        let client = BackendSessionClient(baseURL: URL(string: "http://127.0.0.1:18833")!, appToken: "",
                                          urlSession: session, deviceStore: identity)
        let secure = E2eEngineTests.Memory()
        let engine = E2eEngine(store: E2eStore(secure: secure), backend: HTTPE2eKeysBackend(client: { client }))
        guard await engine.ready() else { return XCTFail("Не удалось зарегистрировать ключи на локальном сервере") }
        let groups = GroupsService(backend: HTTPGroupsBackend(client: { client }), engine: engine, fileURL: nil)
        let sealed = SealedMessagesBackend(inner: BackendMessagesService(client: { client }), engine: engine, secure: secure)
        sealed.groups = groups
        let contact = try await client.redeemInvite(code: code).contact.id
        let folder = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString)
        let url = folder.appendingPathComponent("history.json")
        defer { try? FileManager.default.removeItem(at: folder) }
        let queued = try await loseFirstReply(sealed, contact, url)
        let messages = MessagesService(backend: sealed, store: MessagesStore(fileURL: url))
        messages.groups = groups
        defer { messages.deactivate() }
        await messages.resendPending()
        let retried = try XCTUnwrap(messages.store.messages(for: contact).first)
        XCTAssertEqual(retried.clientID, queued.clientID)
        XCTAssertEqual(retried.text, queued.text)
        XCTAssertEqual(retried.delivery, .sent)
        try await waitForUpdate {
            await messages.sync()
            guard let sent = messages.store.messages(for: contact).first else { return false }
            return sent.outgoing && sent.deliveredAt != nil && sent.readAt != nil
        }
        XCTAssertEqual(messages.store.messages(for: contact).first?.arrival, true)
        XCTAssertEqual(messages.store.draft(for: contact), "draft")
        try await receiveReplies(messages, groups: groups)
        XCTAssertEqual(messages.store.messages(for: contact).count, 1)
        #else
        throw XCTSkip("Только на симуляторе")
        #endif
    }

    /// Тестовый сервер обрывает соединение после записи. Повтор пойдёт уже из заново открытой SQLite.
    private func loseFirstReply(_ backend: SealedMessagesBackend, _ contact: String, _ url: URL) async throws -> ChatMessage {
        let messages = MessagesService(backend: backend, store: MessagesStore(fileURL: url))
        defer { messages.deactivate() }
        messages.store.setDraft("draft", for: contact)
        let failure = await messages.sendArrival(text: "Я дома", to: contact)
        XCTAssertEqual(failure?.code, "network")
        let row = try XCTUnwrap(messages.store.messages(for: contact).first)
        XCTAssertEqual(row.delivery, .failed)
        XCTAssertNil(row.deliveredAt)
        return row
    }

    /// Получить визитку без вывода в журнал и записи на диск.
    private func invite(_ session: URLSession) async throws -> String {
        let endpoint = URL(string: "http://127.0.0.1:18834/f33")!
        let result: (Data, URLResponse)
        do {
            result = try await session.data(from: endpoint)
        } catch let error as URLError where error.code == .cannotConnectToHost {
            throw XCTSkip("Локальный стенд F33 не запущен")
        }
        guard (result.1 as? HTTPURLResponse)?.statusCode == 200,
              let code = String(data: result.0, encoding: .utf8),
              code.range(of: "^[A-Z0-9]{8}$", options: .regularExpression) != nil else {
            throw XCTSkip("У локального стенда F33 нет приглашения")
        }
        return code
    }

    /// От каждого отправителя приходит обычное сообщение с местным временем нажатия.
    private func receiveReplies(_ messages: MessagesService, groups: GroupsService) async throws {
        try await waitForUpdate {
            try await groups.refresh()
            return !groups.groups.isEmpty
        }
        let group = try XCTUnwrap(groups.groups.first)
        let chat = GroupChat.key(group.group.id)
        for phrase in ["Я доехал", "Ich bin angekommen"] {
            try await waitForUpdate {
                await messages.sync()
                return messages.store.messages(for: chat).contains {
                    !$0.outgoing && $0.text?.range(of: "^\(phrase) · [0-9]{4}-[0-9]{2}-[0-9]{2} [0-9]{2}:[0-9]{2}$",
                                                 options: .regularExpression) != nil
                }
            }
            await messages.markRead(contactID: chat)
        }
        XCTAssertEqual(messages.store.messages(for: chat).count, 2)
        // Получатель узнаёт отметку из конверта, но фраза остаётся чужой: повтора и статуса у неё нет (C-0121).
        XCTAssertFalse(messages.store.messages(for: chat).contains { $0.arrival == true })
        XCTAssertEqual(messages.store.messages(for: chat).compactMap { $0.displayArrival?.phrase }.sorted(),
                       ["Ich bin angekommen", "Я доехал"])
        XCTAssertEqual(messages.store.unreadCount(for: chat), 0)
        try await exchangeLocations(messages, chat)
    }

    /// F37. Точка и трансляция телефона видны; своя трансляция обновляется и после остановки остаётся без координат.
    private func exchangeLocations(_ messages: MessagesService, _ chat: String) async throws {
        func incoming() -> [ChatMessage] { messages.store.messages(for: chat).filter { !$0.outgoing && $0.location != nil } }
        try await waitForUpdate {
            await messages.sync()
            return incoming().count == 2
        }
        XCTAssertEqual(incoming().compactMap { $0.displayLocation?.latitude }, [52.51627, 52.51627])
        XCTAssertEqual(incoming().filter { $0.displayLocation?.isRunning(Date()) == true }.count, 1)
        let groups = messages.groups
        let live = LiveLocationController(messages: messages, source: InteropPoints(), journal: LiveJournal(url: nil),
                                          audience: LiveAudience(allows: { _ in true }, members: { key in
                                              GroupChat.groupID(key).flatMap { groups?.find($0) }
                                                  .map { Set($0.members.filter { !$0.me }.map(\.memberID)) }
                                          }), runsLoops: false)
        live.onForeground()
        func fix(_ latitude: Double, _ seconds: TimeInterval) -> LocationFix {
            LocationFix(latitude: latitude, longitude: 13, accuracy: 9, at: Date(timeIntervalSinceNow: seconds))
        }
        let failure = await live.start(in: chat, text: "📍 iOS", fix(53.1, -20), seconds: 900)
        XCTAssertNil(failure)
        live.reconcile()
        // Пауза между точками: собеседник успевает увидеть первую.
        try await Task.sleep(for: .seconds(16))
        await live.take(fix(53.2, 0))
        try await waitForUpdate {
            await messages.sync()
            // Трансляцию удалили у всех: координат не осталось и здесь.
            return incoming().filter { $0.displayLocation != nil }.count == 1
        }
        live.stopAll()
        await live.finishStopped()
        XCTAssertTrue(live.shares.isEmpty)
        XCTAssertEqual(messages.store.messages(for: chat).last { $0.outgoing }?.location?.hasPoint, false)
    }

    /// Обмен только через реальную ленту. Нет отдельного канала для подтверждения получения.
    private func waitForUpdate(_ ready: () async throws -> Bool) async throws {
        let deadline = ContinuousClock.now.advanced(by: .seconds(35))
        repeat {
            if try await ready() { return }
            try await Task.sleep(for: .milliseconds(300))
        } while ContinuousClock.now < deadline
        throw URLError(.timedOut)
    }
}
