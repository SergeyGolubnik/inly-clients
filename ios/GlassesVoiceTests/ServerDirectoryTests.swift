//
//  ServerDirectoryTests.swift
//  Inly · Юнит-тесты: подписанный конфиг сервера
//
//  Что делает: проверяет C-0010 — подпись конфига зашитым ключом, отказ подделанного, просроченного, чужого ключа и
//  http-адресов; кэш между запусками, перебор адресов по `priority`, переключение при сетевом сбое, отказ от старого.
//  Зачем: от каталога зависит, куда приложение шлёт всё; подменённый адрес не должен пройти.
//  Связи: ConfigVerifier, ClientConfig, ServerDirectory, ConfigKeys; формат — `protocol/fixtures/config.payload.json`.
//

import CryptoKit
import XCTest
@testable import GlassesVoice

/// Тесты подписанного конфига и каталога адресов.
@MainActor
final class ServerDirectoryTests: XCTestCase {
    /// Ключ подписи «сервера» теста.
    private let key = P256.Signing.PrivateKey()
    /// «Сейчас».
    private let now = Date(timeIntervalSince1970: 1_800_000_000)
    /// Прямой адрес.
    private let direct = URL(string: "https://inly.chat")!
    /// Адрес через Cloudflare.
    private let europe = URL(string: "https://eu.inly.chat")!
    /// Хранилище теста.
    private var defaults: UserDefaults!

    /// Чистое хранилище на каждый тест.
    override func setUp() {
        super.setUp()
        defaults = UserDefaults(suiteName: "ServerDirectoryTests")!
        defaults.removePersistentDomain(forName: "ServerDirectoryTests")
    }

    /// Проверка с ключом теста под именем `cfg-test`.
    private var verifier: ConfigVerifier {
        ConfigVerifier(keys: ["cfg-test": key.publicKey.derRepresentation.base64EncodedString()])
    }

    /// base64url без `=`.
    private func b64url(_ data: Data) -> String {
        data.base64EncodedString().replacingOccurrences(of: "+", with: "-").replacingOccurrences(of: "/", with: "_")
            .replacingOccurrences(of: "=", with: "")
    }

    /// Подписанный ответ с адресами `urls` (priority по порядку).
    private func signed(_ urls: [String] = ["https://inly.chat", "https://eu.inly.chat"], issuedAt: Int = 1_800_000_000,
                        expiresAt: Int = 1_800_086_400, keyID: String = "cfg-test",
                        signer: P256.Signing.PrivateKey? = nil) -> Data {
        // Список серверов и байты payload.
        let servers = urls.enumerated().map { #"{"url":"\#($1)","region":"r\#($0)","priority":\#($0 + 1)}"# }.joined(separator: ",")
        let payload = Data(#"{"version":1,"issued_at":\#(issuedAt),"expires_at":\#(expiresAt),"min_proto":1,"servers":[\#(servers)],"turn":[],"features":{"messages":true,"calls":true,"video":false,"callkit":true,"attachments":true},"limits":{"message_max_chars":2000,"attachment_max_bytes":26214400,"call_max_minutes":240},"extra":1}"#.utf8)
        // Подпись DER.
        let signature = try! (signer ?? key).signature(for: payload).derRepresentation
        return Data(#"{"payload":"\#(b64url(payload))","signature":"\#(b64url(signature))","key_id":"\#(keyID)"}"#.utf8)
    }

    /// Каталог теста с «сетью» `fetch`.
    private func directory(_ fetch: @escaping @Sendable (URL) async -> Data?) -> ServerDirectory {
        ServerDirectory(defaults: defaults, fetch: fetch, verifier: verifier, now: { [now] in now }, defaultURL: direct)
    }

    /// Подписанный зашитым ключом конфиг принимается; неизвестные поля не мешают.
    func testValidConfigIsAccepted() throws {
        let config = try XCTUnwrap(verifier.verify(signed(), now: now))
        XCTAssertEqual(config.orderedURLs, [direct, europe])
        XCTAssertTrue(config.features.callkit)
        XCTAssertEqual(BackendFeatures(config: config).messageMaxChars, 2000)
    }

    /// Подделка, просрочка, чужой ключ, неизвестный key_id, http-адрес и мусор — отказ.
    func testForgedExpiredAndUnknownAreRejected() {
        XCTAssertNil(verifier.verify(signed(signer: P256.Signing.PrivateKey()), now: now))
        XCTAssertNil(verifier.verify(signed(expiresAt: 1_799_999_999), now: now))
        XCTAssertNil(verifier.verify(signed(keyID: "cfg-nope"), now: now))
        XCTAssertNil(verifier.verify(signed(["http://evil.example"]), now: now))
        XCTAssertNil(verifier.verify(Data("не json".utf8), now: now))
        // Подменённый payload при старой подписи.
        var envelope = try! JSONSerialization.jsonObject(with: signed()) as! [String: Any]
        envelope["payload"] = b64url(Data(#"{"version":1,"issued_at":1,"expires_at":9999999999,"servers":[{"url":"https://evil.example"}]}"#.utf8))
        XCTAssertNil(verifier.verify(try! JSONSerialization.data(withJSONObject: envelope), now: now))
    }

    /// Зашитый ключ cfg-2026-1 — валидный P-256 SPKI (иначе на проде ни один конфиг не пройдёт).
    func testPinnedKeyParses() throws {
        let data = try XCTUnwrap(Data(base64Encoded: try XCTUnwrap(ConfigKeys.pinned["cfg-2026-1"])))
        XCTAssertNoThrow(try P256.Signing.PublicKey(derRepresentation: data))
    }

    /// Без кэша — адрес по умолчанию; обновление идёт по порядку, первый ответивший становится текущим и кэшируется.
    func testRefreshWalksServersInPriorityOrder() async {
        defaults.set(signed(), forKey: StorageKeys.Defaults.clientConfig)
        let fresh = signed(issuedAt: 1_800_000_001)
        let asked = AskedURLs()
        let sut = directory { url in await asked.add(url); return url.host == "inly.chat" ? nil : fresh }
        XCTAssertEqual(sut.activeURL, direct)

        let accepted = await sut.refresh()

        XCTAssertTrue(accepted)
        let order = await asked.urls
        XCTAssertEqual(order, [direct, europe])
        XCTAssertEqual(sut.activeURL, europe)
        XCTAssertEqual(defaults.data(forKey: StorageKeys.Defaults.clientConfig), fresh)
        XCTAssertEqual(directory { _ in nil }.activeURL, direct, "кэш читается при запуске: первый адрес по priority")
    }

    /// Сетевой сбой на текущем адресе переключает на следующий по кругу; сбой на старом адресе — нет.
    func testNetworkFailureSwitchesToNextServer() {
        defaults.set(signed(), forKey: StorageKeys.Defaults.clientConfig)
        let sut = directory { _ in nil }
        sut.reportNetworkFailure(direct)
        XCTAssertEqual(sut.activeURL, europe)
        sut.reportNetworkFailure(direct)
        XCTAssertEqual(sut.activeURL, europe)
        sut.reportNetworkFailure(europe)
        XCTAssertEqual(sut.activeURL, direct)
    }

    /// Просроченный кэш игнорируется; конфиг старше принятого не заменяет его; никто не ответил — всё прежнее.
    func testStaleAndOlderConfigsAreIgnored() async {
        defaults.set(signed(["https://eu.inly.chat"], expiresAt: 1), forKey: StorageKeys.Defaults.clientConfig)
        let expired = directory { _ in nil }
        XCTAssertNil(expired.current)
        XCTAssertEqual(expired.activeURL, direct)
        let none = await expired.refresh()
        XCTAssertFalse(none)

        defaults.set(signed(), forKey: StorageKeys.Defaults.clientConfig)
        let older = signed(["https://eu.inly.chat"], issuedAt: 1_799_999_000)
        let sut = directory { _ in older }
        let accepted = await sut.refresh()
        XCTAssertFalse(accepted)
        XCTAssertEqual(sut.current?.orderedURLs, [direct, europe])
    }
}

/// Адреса, которые спросил каталог (из разных задач).
private actor AskedURLs {
    /// Спрошенные по порядку.
    private(set) var urls: [URL] = []
    /// Запоминает адрес.
    func add(_ url: URL) { urls.append(url) }
}
