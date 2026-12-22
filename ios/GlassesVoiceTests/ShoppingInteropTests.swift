//
//  ShoppingInteropTests.swift
//  Inly · Тесты · Покупки
//
//  Что делает: проверяет обмен покупками между симулятором iOS и JVM через одноразовую группу на loopback.
//  Зачем: проверить настоящий libsignal, обе реализации формата и тихую доставку в обе стороны.
//  Связи: C-0112, SealedMessagesBackend, MessagesService, ShoppingList. Без локального стенда тест пропускается.
//

import XCTest
@testable import GlassesVoice

/// Серверы стенда не должны перенаправлять запросы за пределы loopback.
private final class ShoppingNoRedirect: NSObject, URLSessionTaskDelegate {
    /// Отказ от любых перенаправлений, в том числе при регистрации.
    func urlSession(_ session: URLSession, task: URLSessionTask, willPerformHTTPRedirection response: HTTPURLResponse,
                    newRequest request: URLRequest, completionHandler: @escaping (URLRequest?) -> Void) {
        completionHandler(nil)
    }
}

/// Одноразовый участник iOS. Второй участник на JVM отмечает и удаляет покупку.
@MainActor
final class ShoppingInteropTests: XCTestCase {
    /// Настоящие регистрации и конверты на двух фиксированных локальных адресах.
    func testShoppingWithJVM() async throws {
        #if targetEnvironment(simulator)
        let config = URLSessionConfiguration.ephemeral
        config.urlCache = nil
        config.connectionProxyDictionary = [:]
        config.timeoutIntervalForResource = 10
        let session = URLSession(configuration: config, delegate: ShoppingNoRedirect(), delegateQueue: nil)
        defer { session.invalidateAndCancel() }
        let code = try await invite(session)
        let prefix = "shopping.\(UUID().uuidString)"
        let identity = DeviceIdentity(keys: .init(deviceId: prefix + ".id", token: prefix + ".token", key: prefix + ".key"))
        defer { identity.forget() }
        let client = BackendSessionClient(baseURL: URL(string: "http://127.0.0.1:18831")!, appToken: "",
                                          urlSession: session, deviceStore: identity)
        let secure = E2eEngineTests.Memory()
        let engine = E2eEngine(store: E2eStore(secure: secure), backend: HTTPE2eKeysBackend(client: { client }))
        guard await engine.ready() else { return XCTFail("Не удалось зарегистрировать ключи на локальном сервере") }
        let groups = GroupsService(backend: HTTPGroupsBackend(client: { client }), engine: engine, fileURL: nil)
        guard case .joined(let groupID) = try await groups.join(code: code) else {
            return XCTFail("Тестовая группа ожидает одобрения")
        }
        let chat = GroupChat.key(groupID)
        let sealed = SealedMessagesBackend(inner: BackendMessagesService(client: { client }), engine: engine, secure: secure)
        sealed.groups = groups
        let messages = MessagesService(backend: sealed, store: MessagesStore(fileURL: nil))
        messages.groups = groups
        defer { messages.deactivate() }

        let change = ShoppingChange.add("Tea")
        guard await messages.changeShopping(change, to: chat) == nil else { return XCTFail("Не ушло добавление") }
        let checked = try await waitForUpdate(messages, chat: chat) { rows in
            ShoppingList.from(rows).items.contains { $0.id == change.id && $0.bought && $0.name == "Tea" }
        }
        let item = try XCTUnwrap(ShoppingList.from(checked).items.first { $0.id == change.id })
        guard await messages.changeShopping(item.rename("Green tea"), to: chat) == nil else {
            return XCTFail("Не ушло переименование")
        }
        let removed = try await waitForUpdate(messages, chat: chat) { rows in
            rows.contains { !$0.outgoing && $0.shop?.id == change.id && $0.shop?.removed == true }
        }
        XCTAssertTrue(ShoppingList.from(removed).items.isEmpty)
        XCTAssertFalse(ShoppingList.from(removed).pending)
        XCTAssertNil(messages.store.lastMessage(for: chat))
        XCTAssertEqual(messages.store.unreadCount(for: chat), 0)
        #else
        throw XCTSkip("Только на симуляторе")
        #endif
    }

    /// Получить приглашение без записи на диск и без вывода в журнал.
    private func invite(_ session: URLSession) async throws -> String {
        let endpoint = URL(string: "http://127.0.0.1:18832/f32")!
        let result: (Data, URLResponse)
        do {
            result = try await session.data(from: endpoint)
        } catch let error as URLError where error.code == .cannotConnectToHost {
            throw XCTSkip("Локальный стенд F32 не запущен")
        }
        guard (result.1 as? HTTPURLResponse)?.statusCode == 200,
              let code = String(data: result.0, encoding: .utf8)?.trimmingCharacters(in: .whitespacesAndNewlines),
              code.range(of: "^[A-Za-z0-9]{4}-?[A-Za-z0-9]{4}$", options: .regularExpression) != nil else {
            throw XCTSkip("У локального стенда F32 нет приглашения")
        }
        return code
    }

    /// Ждать очередное изменение второй стороны через обычную ленту, без внешнего канала устройства.
    private func waitForUpdate(_ messages: MessagesService, chat: String,
                               until predicate: ([ChatMessage]) -> Bool) async throws -> [ChatMessage] {
        let deadline = ContinuousClock.now.advanced(by: .seconds(35))
        repeat {
            await messages.sync()
            let rows = messages.store.messages(for: chat)
            if predicate(rows) { return rows }
            try await Task.sleep(for: .milliseconds(300))
        } while ContinuousClock.now < deadline
        throw URLError(.timedOut)
    }
}
