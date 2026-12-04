//
//  BackendSessionClientTests.swift
//  Inly · Тесты клиента сервера Inly
//
//  Что делает: гоняет `BackendSessionClient` через заглушку URLProtocol (ни одного настоящего запроса): повторная
//  регистрация после 401 у `createCall`, одна регистрация на параллельные запросы, ошибка на некодируемом теле.
//  Зачем: повтор после 401 был только у POST, параллельные запросы регистрировали устройство каждый сам, а тело
//  кодировалось через `try?` (ERR-0033).
//  Связи: BackendSessionClient, DeviceIdentity (на тестовых ключах Keychain), StubURLProtocol.
//

import CryptoKit
import XCTest
@testable import GlassesVoice

/// Клиент сервера на заглушке сети.
final class BackendSessionClientTests: XCTestCase {
    /// Идентичность на своих ключах Keychain — кошелёк симулятора не трогается.
    private var identity: DeviceIdentity!
    /// Ключи тестовой идентичности (удаляются после теста).
    private var keys = DeviceIdentity.Keys()

    /// Своя идентичность на уникальных ключах и чистая заглушка.
    override func setUp() {
        super.setUp()
        // Уникальный префикс ключей этого теста.
        let prefix = "test.\(UUID().uuidString)"
        keys = DeviceIdentity.Keys(deviceId: prefix + ".id", token: prefix + ".token", key: prefix + ".key")
        identity = DeviceIdentity(keys: keys)
        StubURLProtocol.reset()
    }

    /// Удаляет тестовые записи Keychain и UserDefaults.
    override func tearDown() {
        KeychainStore.set("", account: keys.deviceId)
        KeychainStore.set("", account: keys.token)
        KeychainStore.set("", account: keys.key)
        StubURLProtocol.reset()
        super.tearDown()
    }

    /// Клиент устройства (без APP_TOKEN) на заглушке сети.
    private func client(appToken: String = "") -> BackendSessionClient {
        // Сессия URL, все запросы которой обрабатывает заглушка.
        let configuration = URLSessionConfiguration.ephemeral
        configuration.protocolClasses = [StubURLProtocol.self]
        return BackendSessionClient(baseURL: URL(string: "https://stub.invalid")!, appToken: appToken,
                                    urlSession: URLSession(configuration: configuration), deviceStore: identity)
    }

    /// Ответ заглушки: статус и JSON-тело.
    private static func json(_ status: Int, _ object: [String: Any]) -> (Int, Data) {
        (status, try! JSONSerialization.data(withJSONObject: object))
    }

    /// Токен отвергнут (401) у известного устройства → новый токен подписью challenge → повтор.
    func testCallSignsInAfterUnauthorized() async throws {
        identity.deviceToken = "old"
        identity.deviceId = "7d1f0c2e-3b4a-4c5d-8e9f-0a1b2c3d4e5f"
        StubURLProtocol.handler = { request in
            switch (request.url?.path, request.value(forHTTPHeaderField: "Authorization")) {
            case ("/v1/calls", "Bearer old"): return Self.json(401, ["error": "unauthorized"])
            case ("/v1/auth/challenge", nil): return Self.json(200, ["challenge": "c-1", "expires_at": 0])
            case ("/v1/auth/token", nil): return Self.json(200, ["token": "new", "token_expires_at": 0])
            case ("/v1/calls", "Bearer new"):
                return Self.json(200, ["call_id": "c1", "state": "created", "ws_url": "wss://stub.invalid/v1/calls/c1/ws"])
            default: return Self.json(500, ["error": "unexpected \(request.url?.path ?? "")"])
            }
        }
        let ticket = try await client().createCall(CallRequest(target: .link(code: nil)))
        XCTAssertEqual(ticket.callID, "c1")
        XCTAssertEqual(identity.deviceToken, "new")
        XCTAssertEqual(StubURLProtocol.paths, ["/v1/calls", "/v1/auth/challenge", "/v1/auth/token", "/v1/calls"])
        // Подпись над id устройства проверяется открытым ключом устройства.
        let sent = try XCTUnwrap(StubURLProtocol.bodies.compactMap { try? JSONSerialization.jsonObject(with: $0) as? [String: Any] }
            .first { $0["device_id"] != nil })
        XCTAssertTrue(try Self.verify(sent["signature"] as? String, challenge: "c-1", subject: "7d1f0c2e-3b4a-4c5d-8e9f-0a1b2c3d4e5f",
                                      publicKey: identity.publicKey()))
    }

    /// F22 С4: устройство отозвано восстановлением на другом телефоне — прежний токен и вход прежним ключом
    /// получают 401; клиент молча регистрирует новую пустую учётную запись тем же ключом и повторяет запрос.
    func testRevokedDeviceRegistersNewAccount() async throws {
        identity.deviceId = "old-id"
        identity.deviceToken = "old"
        // Открытый ключ до запроса: перенос учётной записи ключ не меняет.
        let keyBefore = try identity.publicKey()
        StubURLProtocol.handler = { request in
            switch (request.url?.path, request.value(forHTTPHeaderField: "Authorization")) {
            case ("/v1/delete", "Bearer old"):
                return Self.json(401, ["code": "device_revoked", "error": "Учётная запись перенесена."])
            case ("/v1/auth/challenge", nil):
                return Self.json(200, ["challenge": "c-3", "expires_at": 0])
            case ("/v1/auth/token", nil):
                return Self.json(401, ["code": "device_revoked", "error": "Учётная запись перенесена."])
            case ("/v1/auth/register", nil):
                return Self.json(201, ["device_id": "new-id", "account_id": "new-id", "token": "new", "token_expires_at": 0])
            case ("/v1/delete", "Bearer new"):
                return Self.json(200, ["deleted": true])
            default:
                return Self.json(500, ["error": "unexpected \(request.url?.path ?? "")"])
            }
        }
        try await client().deleteMyData()
        // Отказ → вход прежним ключом → отказ входа → регистрация → повтор запроса.
        XCTAssertEqual(StubURLProtocol.paths,
                       ["/v1/delete", "/v1/auth/challenge", "/v1/auth/token", "/v1/auth/challenge", "/v1/auth/register", "/v1/delete"])
        XCTAssertEqual(identity.deviceId, "new-id")
        // Ключ не менялся, и регистрация подписана им же: public_key в теле — прежний ключ.
        XCTAssertEqual(try identity.publicKey(), keyBefore)
        let sent = try XCTUnwrap(StubURLProtocol.bodies.compactMap { try? JSONSerialization.jsonObject(with: $0) as? [String: Any] }
            .first { $0["public_key"] != nil })
        XCTAssertEqual(sent["public_key"] as? String, keyBefore)
        XCTAssertEqual(sent["platform"] as? String, "ios")
        XCTAssertTrue(try Self.verify(sent["signature"] as? String, challenge: "c-3", subject: keyBefore, publicKey: keyBefore))
    }

    /// Новое устройство регистрируется по ключу: подпись над открытым ключом, id и токен сохраняются.
    func testFirstRequestRegistersByKey() async throws {
        StubURLProtocol.handler = { request in
            switch request.url?.path {
            case "/v1/auth/challenge": return Self.json(200, ["challenge": "c-2", "expires_at": 0])
            case "/v1/auth/register":
                return Self.json(201, ["device_id": "dev-1", "account_id": "acc-1", "token": "t-1", "token_expires_at": 0])
            case "/v1/log": return Self.json(200, ["stored": 0, "dropped": 0])
            default: return Self.json(500, [:])
            }
        }
        try await client().postLog(entries: [], app: [:])
        XCTAssertEqual(StubURLProtocol.paths, ["/v1/auth/challenge", "/v1/auth/register", "/v1/log"])
        XCTAssertEqual(identity.deviceId, "dev-1")
        XCTAssertEqual(identity.deviceToken, "t-1")
        let sent = try XCTUnwrap(StubURLProtocol.bodies.compactMap { try? JSONSerialization.jsonObject(with: $0) as? [String: Any] }
            .first { $0["public_key"] != nil })
        XCTAssertEqual(sent["platform"] as? String, "ios")
        XCTAssertEqual(sent["public_key"] as? String, try identity.publicKey())
        XCTAssertTrue(try Self.verify(sent["signature"] as? String, challenge: "c-2", subject: identity.publicKey(),
                                      publicKey: identity.publicKey()))
    }

    /// Подпись строки входа сходится с открытым ключом (SPKI DER, base64url).
    private static func verify(_ signature: String?, challenge: String, subject: String, publicKey: String) throws -> Bool {
        func decode(_ value: String) -> Data? {
            var b64 = value.replacingOccurrences(of: "-", with: "+").replacingOccurrences(of: "_", with: "/")
            while b64.count % 4 != 0 { b64 += "=" }
            return Data(base64Encoded: b64)
        }
        guard let signature, let sig = decode(signature), let pub = decode(publicKey) else { return false }
        let key = try P256.Signing.PublicKey(derRepresentation: pub)
        return key.isValidSignature(try P256.Signing.ECDSASignature(derRepresentation: sig), for: Data("inly-auth-v1\n\(challenge)\n\(subject)".utf8))
    }

    /// POST /v1/calls: 201 с пустым телом → повтор тем же client_id → билет из ответа-повтора (сирот на сервере нет).
    func testCreateCallRetriesSameClientIDWhenTicketIsLost() async throws {
        identity.deviceToken = "token"
        // Счётчик попыток (класс — замыкание заглушки меняет его по ссылке).
        let attempts = AttemptCounter()
        StubURLProtocol.handler = { request in
            guard request.url?.path == "/v1/calls" else { return Self.json(500, [:]) }
            attempts.value += 1
            if attempts.value == 1 { return (201, Data()) }
            return Self.json(200, ["call_id": "c1", "state": "waiting", "ws_url": "wss://stub.invalid/v1/calls/c1/ws"])
        }
        let ticket = try await client().createCall(CallRequest(target: .link(code: nil)))
        XCTAssertEqual(ticket.callID, "c1")
        // Обе попытки — с одним и тем же client_id.
        let ids = StubURLProtocol.bodies.compactMap { (try? JSONSerialization.jsonObject(with: $0) as? [String: Any])?["client_id"] as? String }
        XCTAssertEqual(ids.count, 2)
        XCTAssertEqual(Set(ids).count, 1)
    }

    /// Пять параллельных запросов без токена → ровно одна регистрация, все получают ответ.
    func testParallelRequestsShareOneRegistration() async throws {
        StubURLProtocol.handler = { request in
            switch request.url?.path {
            case "/v1/auth/challenge":
                return Self.json(200, ["challenge": "c", "expires_at": 0])
            case "/v1/auth/register":
                Thread.sleep(forTimeInterval: 0.2)
                return Self.json(201, ["device_id": "d", "account_id": "a", "token": "single", "token_expires_at": 0])
            case "/v1/log":
                return request.value(forHTTPHeaderField: "Authorization") == "Bearer single"
                    ? Self.json(200, ["ok": true]) : Self.json(401, [:])
            default:
                return Self.json(500, [:])
            }
        }
        let client = client()
        // Пять параллельных записей журнала (запрос с токеном устройства).
        try await withThrowingTaskGroup(of: Void.self) { group in
            for _ in 0..<5 { group.addTask { try await client.postLog(entries: [], app: [:]) } }
            try await group.waitForAll()
        }
        XCTAssertEqual(StubURLProtocol.paths.filter { $0 == "/v1/auth/register" }.count, 1)
        XCTAssertEqual(StubURLProtocol.paths.filter { $0 == "/v1/log" }.count, 5)
    }

    /// Тело, которое не кодируется в JSON, — ошибка `.invalidRequest`, запрос не уходит.
    func testUnencodableBodyThrowsInsteadOfSendingNothing() async {
        StubURLProtocol.handler = { _ in Self.json(200, [:]) }
        do {
            try await client(appToken: "owner").postLog(entries: [["at": Date()]], app: [:])
            XCTFail("a Date is not JSON and must not be sent silently")
        } catch {
            guard case BackendSessionClient.ClientError.invalidRequest? = error as? BackendSessionClient.ClientError else {
                return XCTFail("got \(error)")
            }
        }
        XCTAssertEqual(StubURLProtocol.paths, [])
    }
}

/// Счётчик попыток запроса для заглушки сети.
private final class AttemptCounter: @unchecked Sendable {
    /// Сколько запросов пришло.
    var value = 0
}
