//
//  SosInteropTests.swift
//  Inly · Тесты сообщений
//
//  Что делает: проводит SOS, точку и отбой между iPhone, телефоном JVM и его компьютером на loopback (F39).
//  Зачем: подтвердить шифрование, повтор после потери ответа и один номер у SOS и отбоя с настоящим libsignal.
//  Связи: C-0117, scripts/check-sos.sh, DesktopGroupsLiveTest.sosWithIOS.
//

import XCTest
@testable import GlassesVoice

/// Даже перенаправление не должно вывести тест за пределы loopback.
private final class SosNoRedirect: NSObject, URLSessionTaskDelegate {
    /// Запрещены любые перенаправления.
    func urlSession(_ session: URLSession, task: URLSessionTask, willPerformHTTPRedirection response: HTTPURLResponse,
                    newRequest request: URLRequest, completionHandler: @escaping (URLRequest?) -> Void) {
        completionHandler(nil)
    }
}

/// Одна известная точка.
private final class SosPoint: LocationSource {
    /// Разрешено.
    func access() -> LocationAccess { .precise }
    /// Включена.
    func isEnabled() async -> Bool { true }
    /// Разрешено.
    func request() async -> LocationAccess { .precise }
    /// Точка сразу.
    func fixes(background: Bool) -> AsyncStream<LocationFix> {
        AsyncStream { $0.yield(LocationFix(latitude: 52.51627, longitude: 13.3777, accuracy: 9, at: Date())) }
    }
}

/// Отдельная учётная запись симулятора только для этого теста.
@MainActor
final class SosInteropTests: XCTestCase {
    /// SOS отсюда с потерянным ответом, затем SOS оттуда.
    func testSosWithJVM() async throws {
        #if targetEnvironment(simulator)
        let config = URLSessionConfiguration.ephemeral
        config.urlCache = nil
        config.connectionProxyDictionary = [:]
        config.timeoutIntervalForResource = 10
        let session = URLSession(configuration: config, delegate: SosNoRedirect(), delegateQueue: nil)
        defer { session.invalidateAndCancel() }
        let code = try await invite(session)
        let prefix = "sos.\(UUID().uuidString)"
        let identity = DeviceIdentity(keys: .init(deviceId: prefix + ".id", token: prefix + ".token", key: prefix + ".key"))
        defer { identity.forget() }
        let client = BackendSessionClient(baseURL: URL(string: "http://127.0.0.1:18835")!, appToken: "",
                                          urlSession: session, deviceStore: identity)
        let secure = E2eEngineTests.Memory()
        let engine = E2eEngine(store: E2eStore(secure: secure), backend: HTTPE2eKeysBackend(client: { client }))
        guard await engine.ready() else { return XCTFail("Не удалось зарегистрировать ключи на локальном сервере") }
        let sealed = SealedMessagesBackend(inner: BackendMessagesService(client: { client }), engine: engine, secure: secure)
        let contact = try await client.redeemInvite(code: code).contact.id
        let messages = MessagesService(backend: sealed, store: MessagesStore(fileURL: nil))
        defer { messages.deactivate() }
        let defaults = try XCTUnwrap(UserDefaults(suiteName: prefix))
        defer { UserDefaults().removePersistentDomain(forName: prefix) }
        let live = LiveLocationController(messages: messages, source: SosPoint(), journal: LiveJournal(url: nil),
                                          audience: LiveAudience(allows: { _ in true }, members: { _ in nil }))
        let sos = SosService(messages: messages, live: live, source: SosPoint(), defaults: defaults, allows: { $0 == contact }, pause: { _ in })
        try await sendOwn(sos, messages, contact)
        try await receive(messages, contact)
        #else
        throw XCTSkip("Только на симуляторе")
        #endif
    }

    /// Ответ на первый запрос стенд теряет: SOS ждёт сети и повторяется тем же сообщением, без дубля.
    private func sendOwn(_ sos: SosService, _ messages: MessagesService, _ contact: String) async throws {
        sos.choose(contact, true)
        sos.setWithPlace(true)
        sos.arm(seconds: 1)
        try await waitForUpdate { sos.rows.first?.status == .waiting && sos.place == .added }
        await messages.resendPending()
        try await waitForUpdate {
            await messages.sync()
            let own = messages.store.messages(for: contact).filter(\.outgoing)
            return own.count == 2 && own.allSatisfy { $0.deliveredAt != nil }
        }
        XCTAssertEqual(sos.rows.first?.status, .delivered)
        sos.standDown()
        try await waitForUpdate {
            await messages.sync()
            return sos.rows.first?.status == .delivered
        }
    }

    /// SOS и отбой с Android-слоя: один номер, карточка отменена.
    private func receive(_ messages: MessagesService, _ contact: String) async throws {
        func incoming() -> [SosMark] { messages.store.messages(for: contact).filter { !$0.outgoing }.compactMap(\.displaySos) }
        try await waitForUpdate {
            await messages.sync()
            return incoming().count == 2
        }
        XCTAssertEqual(incoming().map(\.kind), [.on, .off])
        XCTAssertEqual(Set(incoming().map(\.id)).count, 1)
        XCTAssertTrue(SosMark.ended(messages.store.messages(for: contact)).contains(.init(outgoing: false, id: incoming()[0].id)))
        XCTAssertEqual(messages.store.messages(for: contact).count, 5)
    }

    /// Получить визитку без вывода в журнал и записи на диск.
    private func invite(_ session: URLSession) async throws -> String {
        let result: (Data, URLResponse)
        do {
            result = try await session.data(from: URL(string: "http://127.0.0.1:18836/f39")!)
        } catch let error as URLError where error.code == .cannotConnectToHost {
            throw XCTSkip("Локальный стенд F39 не запущен")
        }
        guard (result.1 as? HTTPURLResponse)?.statusCode == 200, let code = String(data: result.0, encoding: .utf8),
              code.range(of: "^[A-Z0-9]{8}$", options: .regularExpression) != nil else {
            throw XCTSkip("У локального стенда F39 нет приглашения")
        }
        return code
    }

    /// Обмен только через реальную ленту.
    private func waitForUpdate(_ ready: () async throws -> Bool) async throws {
        let deadline = ContinuousClock.now.advanced(by: .seconds(35))
        repeat {
            if try await ready() { return }
            try await Task.sleep(for: .milliseconds(300))
        } while ContinuousClock.now < deadline
        throw URLError(.timedOut)
    }
}
