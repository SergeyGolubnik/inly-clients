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
        XCTAssertFalse(messages.store.messages(for: chat).contains { $0.arrival == true })
        XCTAssertEqual(messages.store.unreadCount(for: chat), 0)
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
