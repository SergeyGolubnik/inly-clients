//
//  E2eEngineTests.swift
//  Inly · Тесты · Сквозное шифрование
//
//  Что делает: прогоняет движки двух учётных записей (у Боба — телефон и десктоп) через фейковый сервер ключей:
//  связки, первый конверт prekey и дальше whisper, ответ с копией своим устройствам, повтор конверта, переустановка
//  собеседника, E2E выключено; шифрование файла вложения по частям (C-0049, protocol/e2e.md; как E2eEngineTest.kt).
//  Зачем: шифрование и расшифровка проверяются без сети и без настоящего сервера ключей.
//  Связи: E2eEngine, E2eStore, E2eKeysBackend (фейк ниже), E2eBundle, E2eAttachmentKey, SealedMessagesBackend.
//

import XCTest
@testable import GlassesVoice

/// Сквозное шифрование: два устройства собеседника, свои устройства, переустановка, выключенный E2E, вложения.
@MainActor
final class E2eEngineTests: XCTestCase {
    /// Хранилище в памяти.
    final class Memory: SecureStoring {
        /// Значения по ключам Keychain.
        var map: [String: String] = [:]
        /// Читает значение по ключу.
        func string(for account: String) -> String? { map[account] }
        /// Пишет значение; пустая строка стирает ключ.
        func set(_ value: String, for account: String) { map[account] = value.isEmpty ? nil : value }
    }

    /// Сервер ключей: устройства по (учётная запись, номер).
    final class KeyServer {
        /// Сервер принимает ключи.
        var enabled = true
        /// Загруженные ключи по `учётная запись:номер`.
        var keys: [String: E2eKeysUpload] = [:]
        /// Запас одноразовых EC prekey по устройству.
        var prekeys: [String: [E2ePrekey]] = [:]
        /// Запас одноразовых Kyber prekey по устройству.
        var kyber: [String: [E2eSignedKey]] = [:]

        /// Выдаёт связки устройств учётной записи, кроме `except`; одноразовые prekey забирает из запаса.
        func take(_ account: String, except: UInt32? = nil) -> [E2eBundle] {
            keys.keys.filter { $0.hasPrefix(account + ":") && $0 != "\(account):\(except ?? 0)" }.sorted().map { id in
                let k = keys[id]!
                let ec = prekeys[id]?.isEmpty == false ? prekeys[id]!.removeFirst() : nil
                let ky = kyber[id]?.isEmpty == false ? kyber[id]!.removeFirst() : k.kyberLastResort
                return E2eBundle(deviceNo: UInt32(id.split(separator: ":")[1])!, registrationID: k.registrationID,
                                 identityKey: k.identityKey, signedPrekey: k.signedPrekey, kyberPrekey: ky, prekey: ec)
            }
        }
    }

    /// Устройство учётной записи `account` с номером `no`.
    final class Device: E2eKeysBackend {
        /// Сервер ключей, на котором живёт устройство.
        let server: KeyServer
        /// Учётная запись устройства.
        let account: String
        /// Номер устройства на сервере.
        let no: UInt32
        /// Имя адреса собеседника (к кому ходить за связками).
        let peer: String
        /// Движок устройства.
        /// Хранилище устройства (тест ломает сеанс, стирая записи).
        let memory = Memory()
        /// Часы движка.
        var clock = Date(timeIntervalSince1970: 1_000_000)
        /// Движок устройства на своём хранилище и часах.
        lazy var engine = E2eEngine(store: E2eStore(secure: memory), backend: self, now: { [unowned self] in self.clock })
        /// Ключ устройства на сервере: `учётная запись:номер`.
        var id: String { "\(account):\(no)" }

        /// Запоминает сервер, учётную запись, номер и собеседника.
        init(_ server: KeyServer, _ account: String, _ no: UInt32, peer: String) {
            self.server = server
            self.account = account
            self.no = no
            self.peer = peer
        }

        /// Загрузка ключей: выключенный сервер — `off`, новый identity стирает старые порции.
        func putKeys(_ keys: E2eKeysUpload) async throws {
            guard server.enabled else { throw E2eKeysFailure.off }
            if server.keys[id]?.identityKey != keys.identityKey { server.prekeys[id] = []; server.kyber[id] = [] }
            server.keys[id] = keys
            server.prekeys[id, default: []] += keys.prekeys
            server.kyber[id, default: []] += keys.kyberPrekeys
        }

        /// Пополнение запаса одноразовых prekey.
        func addPrekeys(prekeys: [E2ePrekey], kyber: [E2eSignedKey]) async throws {
            server.prekeys[id, default: []] += prekeys
            server.kyber[id, default: []] += kyber
        }

        /// Остаток одноразовых prekey; выключенный сервер — `off`.
        func count() async throws -> (prekeys: Int, kyber: Int) {
            guard server.enabled else { throw E2eKeysFailure.off }
            return (server.prekeys[id]?.count ?? 0, server.kyber[id]?.count ?? 0)
        }

        /// Связки устройств собеседника.
        func contactBundles(contactID: String) async throws -> [E2eBundle] { server.take(peer) }

        /// Связки моих других устройств — без самого себя.
        func selfBundles() async throws -> [E2eBundle] { server.take(account, except: no) }
    }

    /// Конверт из списка отправки для устройства `no` получателя `to`, отправитель — `from`.
    private func envelope(_ list: [E2eEnvelopeOut], to: String, _ no: UInt32, from: UInt32) -> E2eEnvelopeIn {
        let e = list.first { $0.to == to && $0.deviceNo == no }!
        return E2eEnvelopeIn(type: e.type, body: e.body, senderDeviceNo: from)
    }

    /// Переписка: телефон и десктоп Боба, первый конверт prekey, дальше whisper, копия своим, повтор ленты,
    /// переустановка телефона — новый сеанс.
    func testPhoneAndDesktopConversation() async throws {
        let server = KeyServer()
        let alice = Device(server, "alice", 1, peer: "bob")
        let bobPhone = Device(server, "bob", 1, peer: "alice")
        let bobDesk = Device(server, "bob", 2, peer: "alice")
        for d in [alice, bobPhone, bobDesk] { let ok = await d.engine.ready(); XCTAssertTrue(ok) }

        let hi = Data("привет".utf8)
        let sealedOpt = await alice.engine.seal(contactID: "c-bob", hi)
        let sealed = try XCTUnwrap(sealedOpt)
        XCTAssertEqual(sealed.map(\.deviceNo), [1, 2])
        XCTAssertTrue(sealed.allSatisfy { $0.type == "prekey" && $0.to == "peer" })
        let toPhone = envelope(sealed, to: "peer", 1, from: 1)
        XCTAssertEqual(bobPhone.engine.open(contactID: "c-alice", outgoing: false, toPhone), hi)
        XCTAssertEqual(bobDesk.engine.open(contactID: "c-alice", outgoing: false, envelope(sealed, to: "peer", 2, from: 1)), hi)
        XCTAssertEqual(bobPhone.engine.open(contactID: "c-alice", outgoing: false, toPhone), hi, "повтор ленты")

        let back = Data("ок".utf8)
        let replyOpt = await bobDesk.engine.seal(contactID: "c-alice", back)
        let reply = try XCTUnwrap(replyOpt)
        XCTAssertEqual(Set(reply.map { "\($0.to)\($0.deviceNo)" }), ["peer1", "self1"])
        XCTAssertEqual(alice.engine.open(contactID: "c-bob", outgoing: false, envelope(reply, to: "peer", 1, from: 2)), back)
        XCTAssertEqual(bobPhone.engine.open(contactID: "c-alice", outgoing: true, envelope(reply, to: "self", 1, from: 2)), back)

        let nextOpt = await alice.engine.seal(contactID: "c-bob", Data("ещё".utf8))
        let next = try XCTUnwrap(nextOpt)
        XCTAssertEqual(next.first { $0.deviceNo == 2 }?.type, "whisper")

        // Переустановка телефона Боба: новый identity; после keys_changed — новый сеанс.
        let bobNew = Device(server, "bob", 1, peer: "alice")
        let ok = await bobNew.engine.ready()
        XCTAssertTrue(ok)
        alice.engine.forgetDevices("c-bob")
        let freshOpt = await alice.engine.seal(contactID: "c-bob", Data("снова".utf8))
        let fresh = try XCTUnwrap(freshOpt)
        XCTAssertEqual(fresh.first { $0.deviceNo == 1 }?.type, "prekey")
        XCTAssertEqual(bobNew.engine.open(contactID: "c-alice", outgoing: false, envelope(fresh, to: "peer", 1, from: 1)),
                       Data("снова".utf8))
        XCTAssertNil(bobPhone.engine.open(contactID: "c-alice", outgoing: false, envelope(fresh, to: "peer", 1, from: 1)))
    }

    /// Без ключей собеседника и при выключенном E2E шифровать некому — движок отвечает nil/false.
    func testPlainWhenOffOrNoPeerKeys() async {
        let server = KeyServer()
        let alice = Device(server, "alice", 1, peer: "bob")
        let none = await alice.engine.seal(contactID: "c-bob", Data([1]))
        XCTAssertNil(none)
        let off = KeyServer()
        off.enabled = false
        let carol = Device(off, "carol", 1, peer: "bob")
        let ready = await carol.engine.ready()
        XCTAssertFalse(ready)
    }

    /// Файл вложения: шифрование по частям и обратная расшифровка, испорченная часть — nil.
    func testAttachmentPartsRoundTrip() throws {
        let key = Data((0..<32).map { UInt8($0) })
        let file = Data((0..<(SealedMessagesBackend.chunk * 2 + 777)).map { UInt8($0 % 251) })
        var sealed = Data()
        var index = 0
        for start in stride(from: 0, to: file.count, by: SealedMessagesBackend.chunk) {
            sealed += try SealedMessagesBackend.seal(key, index, file[start..<min(file.count, start + SealedMessagesBackend.chunk)])
            index += 1
        }
        XCTAssertEqual(sealed.count, file.count + 3 * 16)
        let meta = E2eAttachmentKey(id: "a1", key: key.base64EncodedString(), mime: "application/pdf", name: "x.pdf",
                                    size: file.count, chunk: SealedMessagesBackend.chunk)
        XCTAssertEqual(SealedMessagesBackend.open(sealed, meta), file)
        var broken = sealed
        broken[10] ^= 1
        XCTAssertNil(SealedMessagesBackend.open(broken, meta))
    }

    /// Лента публикует ключи устройства, которое ещё не писало (ERR-0066).
    func testFeedPublishesKeys() async throws {
        let server = KeyServer()
        let bob = Device(server, "bob", 1, peer: "alice")
        let sealed = SealedMessagesBackend(inner: FakeMessagesBackend(), engine: bob.engine, secure: Memory())
        _ = try await sealed.feed(since: 0, limit: 100)
        XCTAssertNotNil(server.keys["bob:1"])
    }

    /// Содержимое без `v` (ранний Android) разбирается как версия 1.
    func testContentWithoutVersion() throws {
        let content = try JSONDecoder().decode(E2eContent.self, from: Data(#"{"text":"hi"}"#.utf8))
        XCTAssertEqual(content, E2eContent(text: "hi"))
    }

    /// C-0064: сеанс у получателя пропал — конверт не открывается; переотправка новым сеансом доходит, дальше — в обе стороны.
    func testBrokenSessionHealsByReseal() async throws {
        let server = KeyServer()
        let alice = Device(server, "alice", 1, peer: "bob")
        let bob = Device(server, "bob", 1, peer: "alice")
        for d in [alice, bob] { let ok = await d.engine.ready(); XCTAssertTrue(ok) }
        let firstOpt = await alice.engine.seal(contactID: "c-bob", Data("1".utf8))
        let first = try XCTUnwrap(firstOpt)
        XCTAssertEqual(bob.engine.open(contactID: "c-alice", outgoing: false, envelope(first, to: "peer", 1, from: 1)), Data("1".utf8))
        let replyOpt = await bob.engine.seal(contactID: "c-alice", Data("ok".utf8))
        let reply = try XCTUnwrap(replyOpt)
        XCTAssertNotNil(alice.engine.open(contactID: "c-bob", outgoing: false, envelope(reply, to: "peer", 1, from: 1)))

        // Сеанс у Боба пропал.
        for key in bob.memory.map.keys where key.hasPrefix("e2e.sess") { bob.memory.map[key] = nil }
        let second = Data("второе".utf8)
        let lostOpt = await alice.engine.seal(contactID: "c-bob", second)
        let lost = try XCTUnwrap(lostOpt)
        XCTAssertEqual(lost.first?.type, "whisper")
        XCTAssertNil(bob.engine.open(contactID: "c-alice", outgoing: false, envelope(lost, to: "peer", 1, from: 1)))

        // Просьба → Алиса начинает новый сеанс тем же текстом.
        let healedOpt = await alice.engine.reseal(contactID: "c-bob", toSelf: false, deviceNo: 1, second)
        let healed = try XCTUnwrap(healedOpt)
        XCTAssertEqual(healed.type, "prekey")
        XCTAssertEqual(bob.engine.open(contactID: "c-alice", outgoing: false,
                                       E2eEnvelopeIn(type: healed.type, body: healed.body, senderDeviceNo: 1)), second)
        let backOpt = await bob.engine.seal(contactID: "c-alice", Data("дошло".utf8))
        let back = try XCTUnwrap(backOpt)
        XCTAssertEqual(alice.engine.open(contactID: "c-bob", outgoing: false, envelope(back, to: "peer", 1, from: 1)), Data("дошло".utf8))
    }

    /// Содержимое для переотправки живёт 7 дней.
    func testSentContentExpires() {
        let bob = Device(KeyServer(), "bob", 1, peer: "alice")
        bob.engine.keepSent(["k1", "id1"], Data("привет".utf8))
        XCTAssertEqual(bob.engine.sentContent("id1"), Data("привет".utf8))
        XCTAssertEqual(bob.engine.sentContent(nil, "k1"), Data("привет".utf8))
        bob.clock += 8 * 86_400
        XCTAssertNil(bob.engine.sentContent("id1", "k1"))
    }

    /// Заглушка заменяется текстом переотправленного конверта; повтор заглушки не затирает текст (ERR-0077).
    func testFeedApplyHealsPlaceholder() {
        let stub = L10n.Chat.messageUnreadable
        var message = ChatMessage(item: FakeMessagesBackend.incoming(id: "m1", seq: 1, contactID: "c", text: stub), contactID: "c")
        message.apply(FakeMessagesBackend.incoming(id: "m1", seq: 5, contactID: "c", text: "привет"))
        XCTAssertEqual(message.text, "привет")
        message.apply(FakeMessagesBackend.incoming(id: "m1", seq: 6, contactID: "c", text: stub))
        XCTAssertEqual(message.text, "привет")
    }
}
