//
//  RecoveryPhraseTests.swift
//  Inly · Тесты резервной фразы
//
//  Что делает: словарь совпадает с protocol/bip39-english.txt; тестовые векторы protocol/recovery.md; ошибки ввода;
//  новая фраза проходит проверку; восстановление на заглушке сети — пустая учётная запись удалена, ключ новый,
//  подпись `inly-recover-v1` новым ключом, id телефона и токен сохранены; отказ — `RecoveryFailure.invalid`.
//  Зачем: фраза и ключи обязаны совпадать с Android и сервером (ADR-069).
//  Связи: RecoveryPhrase, Bip39Words, BackendSessionClient+Recovery, DeviceIdentity, StubURLProtocol.
//

import CryptoKit
import XCTest
@testable import GlassesVoice

/// Резервная фраза.
final class RecoveryPhraseTests: XCTestCase {
    /// Идентичность на своих ключах Keychain.
    private var identity: DeviceIdentity!
    /// Ключи тестовой идентичности (удаляются после теста).
    private var keys = DeviceIdentity.Keys()

    /// Векторы recovery.md: фраза → recovery_id, recovery_auth, verifier.
    private static let vectors: [(String, [String])] = [
        ("abandon abandon abandon abandon abandon abandon abandon abandon abandon abandon abandon about",
         ["BavT2acBTGFyiJJP4CJMGg", "bRicw7dL3FB4ZqlWE7V5wOKwKftsJ-DqxQqDopC8A4I", "u_cTouRmEt_6zIRm8FZI4dFlq1Dl47jGlIi9T1mwF0I"]),
        ("legal winner thank year wave sausage worth useful legal winner thank yellow",
         ["xEZyr10sMf-v4AvQ21C1ug", "fBbC-VQOv9-kUOQtoHw1puna1oOUm_M93-8_68TnDp0", "xzpfzs9Bd0uOQIrxdnNJ_mJCY4aoZ6wCTZC44V69Qvc"]),
        ("zoo zoo zoo zoo zoo zoo zoo zoo zoo zoo zoo wrong",
         ["4axYYOqeZ6JtsQX7hziGmg", "it0C-eRUMPeVkB9vc8D0iRpq3_3R52W9utJuW5HI5eA", "Blqw6J6EVO1CZDzjVz8RZEG_hc3yxR8wzIbCeY8sDFg"]),
    ]

    /// Своя идентичность на уникальных ключах и чистая заглушка.
    override func setUp() {
        super.setUp()
        // Уникальный префикс ключей этого теста.
        let prefix = "test.\(UUID().uuidString)"
        keys = DeviceIdentity.Keys(deviceId: prefix + ".id", token: prefix + ".token", key: prefix + ".key")
        identity = DeviceIdentity(keys: keys)
        StubURLProtocol.reset()
    }

    /// Удаляет тестовые записи Keychain.
    override func tearDown() {
        KeychainStore.set("", account: keys.deviceId)
        KeychainStore.set("", account: keys.token)
        KeychainStore.set("", account: keys.key)
        StubURLProtocol.reset()
        super.tearDown()
    }

    /// Словарь — байт в байт файл протокола (SHA-256 bitcoin/bips english.txt).
    func testWordlistMatchesProtocol() {
        // Словарь текстом, как в файле.
        let text = Bip39Words.all.map { $0 + "\n" }.joined()
        let hash = SHA256.hash(data: Data(text.utf8)).map { String(format: "%02x", $0) }.joined()
        XCTAssertEqual(Bip39Words.all.count, 2048)
        XCTAssertEqual(hash, "2f5eed53a4727b4bf8880d8f3f199efc90e58503646d9ff8eff3a2ed3b24dbda")
    }

    /// Векторы recovery.md и обратный путь энтропия → слова.
    func testVectors() throws {
        for (phrase, expected) in Self.vectors {
            guard case .valid(let entropy) = RecoveryPhrase.check(phrase) else { return XCTFail(phrase) }
            // Ключи фразы.
            let k = RecoveryPhrase.keys(entropy)
            XCTAssertEqual([k.recoveryID, k.recoveryAuth, k.verifier], expected)
            XCTAssertEqual(RecoveryPhrase.words(entropy), phrase.split(separator: " ").map(String.init))
        }
    }

    /// Ошибки ввода; регистр и пробелы не мешают; новая фраза верна; подсказки.
    func testInputAndGenerate() {
        XCTAssertEqual(RecoveryPhrase.check(Array(repeating: "abandon", count: 11)), .wrongCount(11))
        XCTAssertEqual(RecoveryPhrase.check("zoo zoo zoo zooo zoo zoo zoo zoo zoo zoo zoo wrong"), .unknownWord(3))
        XCTAssertEqual(RecoveryPhrase.check(Array(repeating: "abandon", count: 12)), .badChecksum)
        if case .valid = RecoveryPhrase.check("  ZOO zoo\tzoo zoo zoo zoo zoo zoo zoo zoo zoo   Wrong ") {} else { XCTFail("регистр") }
        for _ in 0..<50 {
            if case .valid = RecoveryPhrase.check(RecoveryPhrase.generate()) {} else { XCTFail("новая фраза") }
        }
        XCTAssertEqual(RecoveryPhrase.suggestions("ab"), ["abandon", "ability", "able", "about"])
        XCTAssertEqual(RecoveryPhrase.suggestions(""), [])
    }

    /// Восстановление: удаление пустой учётной записи, новый ключ, подпись, сохранённые id и токен.
    func testRecoverRotatesKeyAndAdopts() async throws {
        identity.deviceId = "fresh-id"
        identity.deviceToken = "fresh-token"
        // Ключ до восстановления.
        let oldKey = try identity.publicKey()
        StubURLProtocol.handler = { request in
            switch request.url?.path {
            case "/v1/delete": return Self.json(200, ["deleted": true])
            case "/v1/auth/challenge": return Self.json(200, ["challenge": "c-1", "expires_at": 0])
            case "/v1/auth/recover":
                return Self.json(200, ["device_id": "phone-id", "account_id": "a", "token": "recovered", "token_expires_at": 0])
            default: return Self.json(500, ["error": "unexpected"])
            }
        }
        guard case .valid(let entropy) = RecoveryPhrase.check(Self.vectors[2].0) else { return XCTFail() }
        try await client().recoverAccount(entropy: entropy)
        XCTAssertEqual(StubURLProtocol.paths, ["/v1/auth/challenge", "/v1/auth/recover"], "учётная запись телефона не удаляется (ERR-0087)")
        XCTAssertEqual(identity.deviceId, "phone-id")
        XCTAssertEqual(identity.deviceToken, "recovered")
        // Новый ключ.
        let newKey = try identity.publicKey()
        XCTAssertNotEqual(oldKey, newKey)
        // Тело восстановления.
        let sent = try XCTUnwrap(StubURLProtocol.bodies.compactMap { try? JSONSerialization.jsonObject(with: $0) as? [String: Any] }
            .first { $0["recovery_auth"] != nil })
        XCTAssertEqual(sent["public_key"] as? String, newKey)
        XCTAssertEqual(sent["recovery_id"] as? String, Self.vectors[2].1[0])
        // Подпись новым ключом над строкой восстановления.
        let der = try XCTUnwrap(Self.data(base64url: newKey))
        let signature = try XCTUnwrap(Self.data(base64url: sent["signature"] as? String ?? ""))
        let key = try P256.Signing.PublicKey(derRepresentation: der)
        let text = "inly-recover-v1\nc-1\n\(newKey)\n\(Self.vectors[2].1[0])"
        XCTAssertTrue(key.isValidSignature(try P256.Signing.ECDSASignature(derRepresentation: signature), for: Data(text.utf8)))
    }

    /// Фраза не подошла: `RecoveryFailure.invalid`, id не сохранён.
    func testRecoverRefused() async {
        StubURLProtocol.handler = { request in
            switch request.url?.path {
            case "/v1/auth/challenge": return Self.json(200, ["challenge": "c-1", "expires_at": 0])
            default: return Self.json(401, ["code": "recovery_invalid", "error": "x"])
            }
        }
        guard case .valid(let entropy) = RecoveryPhrase.check(Self.vectors[0].0) else { return XCTFail() }
        do {
            try await client().recoverAccount(entropy: entropy)
            XCTFail("ждали отказ")
        } catch {
            XCTAssertEqual(error as? RecoveryFailure, .invalid)
        }
        XCTAssertNil(identity.deviceId)
    }

    /// Клиент устройства на заглушке сети.
    private func client() -> BackendSessionClient {
        // Сессия URL, все запросы которой обрабатывает заглушка.
        let configuration = URLSessionConfiguration.ephemeral
        configuration.protocolClasses = [StubURLProtocol.self]
        return BackendSessionClient(baseURL: URL(string: "https://stub.invalid")!, appToken: "",
                                    urlSession: URLSession(configuration: configuration), deviceStore: identity)
    }

    /// Ответ заглушки: статус и JSON-тело.
    private static func json(_ status: Int, _ object: [String: Any]) -> (Int, Data) {
        (status, try! JSONSerialization.data(withJSONObject: object))
    }

    /// base64url → байты.
    private static func data(base64url: String) -> Data? {
        // base64 с выравниванием.
        var text = base64url.replacingOccurrences(of: "-", with: "+").replacingOccurrences(of: "_", with: "/")
        while text.count % 4 != 0 { text += "=" }
        return Data(base64Encoded: text)
    }
}
