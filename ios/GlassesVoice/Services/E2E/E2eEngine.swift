//
//  E2eEngine.swift
//  Inly · Сквозное шифрование
//
//  Что делает: держит ключи этого устройства на сервере (создаёт, загружает, пополняет, меняет signed prekey раз в
//  неделю), шифрует содержимое конвертами на каждое устройство собеседника и мои другие, расшифровывает конверт ленты.
//  Зачем: libsignal (ADR-059) — сеанс Double Ratchet на каждое устройство; сервер видит только шифротекст (C-0049).
//  Связи: E2eStore, E2eKeysBackend; пользуется SealedMessagesBackend. Поведение — как E2eEngine.kt на Android.
//  Всё на главном акторе: операции идут по одной, ratchet не терпит параллельных шифрований одного сеанса.
//

import CryptoKit
import Foundation
import LibSignalClient

/// Движок сквозного шифрования.
@MainActor
final class E2eEngine {
    /// Имя адреса моих других устройств.
    static let selfName = "self"

    /// Хранилище ключей и сеансов устройства.
    private let store: E2eStore
    /// Ответ на вопросы «ключи на сервере?» и «связки устройства?».
    private let backend: E2eKeysBackend
    /// Часы движка (в тестах подменяются).
    private let now: () -> Date
    /// Контекст libsignal для вызовов без своего (у движка один поток).
    private let context = NullContext()
    /// Устройства (с ключами) по имени адреса; сброс — при mismatch и keys_changed.
    private var devices: [String: Set<UInt32>] = [:]
    /// Когда последний раз проверяли сервер.
    private var checkedAt: Date = .distantPast
    /// Сервер принимает ключи (nil — ещё не спрашивали).
    private(set) var enabled: Bool?

    /// Запоминает хранилище, сервер ключей и часы.
    init(store: E2eStore, backend: E2eKeysBackend, now: @escaping () -> Date = Date.init) {
        self.store = store
        self.backend = backend
        self.now = now
    }

    /// Проверить ключи на сервере при следующем обращении (восстановление по фразе стёрло их там, C-0050).
    func recheck() {
        checkedAt = .distantPast
    }

    /// Ключи на сервере есть и свежие; E2E выключено — false.
    func ready() async -> Bool {
        // Локальную историю можно открывать после удаления, ключи для новой ленты не создаём.
        guard !DeviceIdentity.shared.accountDeleted else { return false }
        let t = now()
        if t.timeIntervalSince(checkedAt) < Tuning.recheck, let enabled { return enabled }
        checkedAt = t
        DeviceIdentity.shared.withAccountKeys { store.ensureIdentity() }
        let signedAt = Double(store.meta("signed_at") ?? "") ?? 0
        let left: (prekeys: Int, kyber: Int)?
        do { left = try await backend.count() } catch E2eKeysFailure.off { return off() } catch { left = nil }
        // Сервер не ответил — ключи не перевыпускаем (ERR-0082: сбой сети давал новый signed prekey), переспросим.
        if left == nil, signedAt != 0 {
            checkedAt = .distantPast
            return enabled == true
        }
        let fresh = signedAt == 0 || left == nil || (left?.prekeys == 0 && left?.kyber == 0)
            || t.timeIntervalSince1970 - signedAt > Tuning.rotate
        if fresh {
            do {
                try await backend.putKeys(try uploadBody(t))
            } catch E2eKeysFailure.off {
                return off()
            } catch {
                checkedAt = .distantPast
                return enabled == true
            }
        } else if let left, left.prekeys < Tuning.low || left.kyber < Tuning.low {
            if let more = try? newPrekeys(Tuning.batch), let kyber = try? newKyberPrekeys(Tuning.batch) {
                try? await backend.addPrekeys(prekeys: more, kyber: kyber)
            }
        }
        enabled = true
        return true
    }

    /// Сбрасывает кэш устройств `name` (contact_id или `selfName`); nil — все.
    func forgetDevices(_ name: String? = nil) {
        if let name { devices[name] = nil } else { devices.removeAll() }
    }

    /// Есть кому шифровать в чате.
    func canSeal(contactID: String) async -> Bool {
        guard await ready() else { return false }
        return !(await devicesOf(contactID) ?? []).isEmpty
    }

    /// Шифрует `plaintext` для чата; nil — шифровать некому (слать открыто).
    func seal(contactID: String, _ plaintext: Data) async -> [E2eEnvelopeOut]? {
        try? await sealRequired(contactID: contactID, plaintext)
    }

    /// Быстрые фразы. Сбой запроса повторится при подключении, отсутствие ключей требует ручного повтора.
    func sealRequired(contactID: String, _ plaintext: Data) async throws -> [E2eEnvelopeOut] {
        let missing = MessageFailure.server(code: "e2e_required", status: 409)
        guard await ready() else { throw enabled == false ? missing : MessageFailure.network("keys") }
        guard let peer = await devicesOf(contactID) else { throw MessageFailure.network("bundles") }
        guard !peer.isEmpty else {
            forgetDevices(contactID)
            throw missing
        }
        let mine = await devicesOf(Self.selfName) ?? []
        do {
            return try peer.sorted().map { try envelope("peer", contactID, $0, plaintext) }
                + mine.sorted().map { try envelope("self", Self.selfName, $0, plaintext) }
        } catch {
            AppLog.shared.note(.talk, "e2e: не зашифровано (\(type(of: error)))")
            forgetDevices(contactID)
            throw missing
        }
    }

    /// Шифрует `plaintext` для группы (C-0051, ADR-071): конверт на каждое устройство каждого участника (`to: member`)
    /// и каждое моё другое (`toSelf: false` — без моих, адресное `only`, C-0071). Адрес участника — `GroupRecipient.address`.
    /// У `call_key` список вошедших может быть пустым при смене ключа. У прочих сообщений он nil.
    /// nil — сервер не отдал связки (повторить позже); у участника без ключей конвертов нет.
    func sealGroup(groupID: String, _ recipients: [GroupRecipient], _ plaintext: Data, toSelf: Bool = true,
                   callKeyNewcomers: Set<String>? = nil) async -> [E2eEnvelopeOut]? {
        guard await ready() else { return nil }
        var out: [E2eEnvelopeOut] = []
        do {
            for recipient in recipients {
                let name = recipient.address(groupID)
                // После переноса телефона member_id и номер устройства прежние, а ключ мог смениться.
                if callKeyNewcomers?.contains(recipient.memberID.lowercased()) == true { forgetDevices(name) }
                guard let nos = await devicesOf(name, forCallKey: callKeyNewcomers != nil) else { return nil }
                for no in nos.sorted() {
                    var envelope = try envelope("member", name, no, plaintext)
                    envelope.memberID = recipient.memberID
                    out.append(envelope)
                }
            }
            if toSelf {
                for no in (await devicesOf(Self.selfName) ?? []).sorted() { out.append(try envelope("self", Self.selfName, no, plaintext)) }
            }
        } catch {
            AppLog.shared.note(.talk, "e2e: группа не зашифрована (\(type(of: error)))")
            return nil
        }
        return out
    }

    /// Забывает расшифрованное конверта (ключ кадров звонка не хранится — group-calls.md § E2EE).
    func forgetOpened(_ envelope: E2eEnvelopeIn) {
        store.forgetPlain(Self.digest(envelope.body))
    }

    /// Расшифровывает конверт; nil — не удалось. Повтор того же конверта отдаёт запомненное.
    func open(contactID: String?, outgoing: Bool, _ envelope: E2eEnvelopeIn) -> Data? {
        let digest = Self.digest(envelope.body)
        if let kept = store.plain(digest) { return kept }
        guard let name = outgoing ? Self.selfName : contactID, let bytes = Data(base64Encoded: envelope.body),
              let address = try? ProtocolAddress(name: name, deviceId: envelope.senderDeviceNo) else { return nil }
        do {
            let plain: Data
            if envelope.type == "prekey" {
                plain = try signalDecryptPreKey(message: try PreKeySignalMessage(bytes: bytes), from: address,
                                                sessionStore: store, identityStore: store, preKeyStore: store,
                                                signedPreKeyStore: store, kyberPreKeyStore: store, context: context)
            } else {
                plain = try signalDecrypt(message: try SignalMessage(bytes: bytes), from: address, sessionStore: store,
                                          identityStore: store, context: context)
            }
            store.keepPlain(digest, plain)
            return plain
        } catch {
            AppLog.shared.note(.talk, "e2e: не расшифровано (\(type(of: error)))")
            return nil
        }
    }

    /// Самовосстановление (ADR-068): с устройством `deviceNo` (`toSelf` — моё другое, иначе собеседника) — новый сеанс
    /// из свежей связки поверх старого (прежнее состояние libsignal держит в архиве), конверт с `plaintext`.
    /// nil — связки нет или шифрование не вышло.
    func reseal(contactID: String, toSelf: Bool, deviceNo: UInt32, _ plaintext: Data,
                memberID: String? = nil) async -> E2eEnvelopeOut? {
        guard await ready() else { return nil }
        let name = toSelf ? Self.selfName : contactID
        devices[name] = nil
        guard let ready = await devicesOf(name, renew: deviceNo), ready.contains(deviceNo) else { return nil }
        do {
            // Группа (C-0051): `contactID` — адрес участника, конверт `to: member` с его member_id.
            var out = try envelope(toSelf ? "self" : memberID != nil ? "member" : "peer", name, deviceNo, plaintext)
            if !toSelf { out.memberID = memberID }
            return out
        } catch {
            AppLog.shared.note(.talk, "e2e: переотправка не зашифрована (\(type(of: error)))")
            return nil
        }
    }

    /// Запоминает содержимое своего сообщения под `keys` (client_id, id) для переотправки.
    func keepSent(_ keys: [String], _ plaintext: Data) {
        store.keepSent(keys.filter { !$0.isEmpty }, plaintext, now: now())
    }

    /// Содержимое своего сообщения по id или client_id; nil — нет или старше 7 дней.
    func sentContent(_ keys: String?...) -> Data? {
        keys.compactMap { $0 }.lazy.compactMap { self.store.sent($0, now: self.now()) }.first
    }

    /// Сколько раз уже просили переотправить `messageID`; `bump` — ещё одна просьба.
    @discardableResult
    func retryAttempts(_ messageID: String, bump: Bool = false) -> Int {
        let n = Int(store.meta("retry." + messageID) ?? "") ?? 0
        if bump { store.setMeta("retry." + messageID, String(n + 1)) }
        return n
    }

    // MARK: - Внутреннее

    /// Шифрует `plaintext` для одного устройства: открытый ключ адресата, конверт Signal с типом `prekey`/`whisper`.
    private func envelope(_ to: String, _ name: String, _ no: UInt32, _ plaintext: Data) throws -> E2eEnvelopeOut {
        let address = try ProtocolAddress(name: name, deviceId: no)
        let message = try signalEncrypt(message: plaintext, for: address, sessionStore: store, identityStore: store,
                                        context: context)
        let type = message.messageType == .preKey ? "prekey" : "whisper"
        return E2eEnvelopeOut(to: to, deviceNo: no, type: type, body: message.serialize().base64EncodedString())
    }

    /// Устройства с ключами: из кэша или по связкам (новым — сеанс из связки, исчезнувшим — сеанс стирается).
    private func devicesOf(_ name: String, renew: UInt32? = nil, forCallKey: Bool = false) async -> Set<UInt32>? {
        if let cached = devices[name] { return cached }
        let bundles: [E2eBundle]
        do {
            if name == Self.selfName {
                bundles = try await backend.selfBundles()
            } else if let member = GroupRecipient.parse(name) {
                bundles = try await backend.memberBundles(groupID: member.groupID, memberID: member.memberID)
            } else {
                bundles = try await backend.contactBundles(contactID: name)
            }
        } catch { return nil }
        let known = store.sessionDevices(name)
        for bundle in bundles {
            guard let address = try? ProtocolAddress(name: name, deviceId: bundle.deviceNo) else { continue }
            let same = (try? store.identity(for: address, context: context))??.serialize() == bundle.identityKey
            if known.contains(bundle.deviceNo), same, bundle.deviceNo != renew { continue }
            do {
                try processPreKeyBundle(try libsignalBundle(bundle), for: address, sessionStore: store, identityStore: store,
                                        context: context)
            } catch {
                AppLog.shared.note(.talk, "e2e: связка не принята (\(type(of: error)))")
                // Не шифровать старому телефону при ошибке проверки новой связки.
                if forCallKey && !same && known.contains(bundle.deviceNo) { return nil }
            }
        }
        let nos = Set(bundles.map(\.deviceNo))
        for gone in known.subtracting(nos) {
            if let address = try? ProtocolAddress(name: name, deviceId: gone) { store.deleteSession(address) }
        }
        let ready = Set(nos.filter { no in (try? ProtocolAddress(name: name, deviceId: no)).map(store.hasSession) ?? false })
        devices[name] = ready
        return ready
    }

    /// Связка сервера → PreKeyBundle libsignal (с одноразовым prekey или без, на last-resort Kyber).
    private func libsignalBundle(_ b: E2eBundle) throws -> PreKeyBundle {
        let identity = try IdentityKey(bytes: b.identityKey)
        let signed = try PublicKey(b.signedPrekey.publicKey)
        let kyber = try KEMPublicKey(b.kyberPrekey.publicKey)
        if let prekey = b.prekey {
            return try PreKeyBundle(registrationId: b.registrationID, deviceId: b.deviceNo, prekeyId: prekey.id,
                                    prekey: try PublicKey(prekey.publicKey), signedPrekeyId: b.signedPrekey.id,
                                    signedPrekey: signed, signedPrekeySignature: b.signedPrekey.signature,
                                    identity: identity, kyberPrekeyId: b.kyberPrekey.id, kyberPrekey: kyber,
                                    kyberPrekeySignature: b.kyberPrekey.signature)
        }
        return try PreKeyBundle(registrationId: b.registrationID, deviceId: b.deviceNo, signedPrekeyId: b.signedPrekey.id,
                                signedPrekey: signed, signedPrekeySignature: b.signedPrekey.signature, identity: identity,
                                kyberPrekeyId: b.kyberPrekey.id, kyberPrekey: kyber,
                                kyberPrekeySignature: b.kyberPrekey.signature)
    }

    /// Сервер выключил E2E: запоминает это и отвечает false.
    private func off() -> Bool {
        enabled = false
        return false
    }

    /// Тело `PUT /v1/keys`: новый signed prekey и last-resort Kyber, первая порция одноразовых.
    private func uploadBody(_ t: Date) throws -> E2eKeysUpload {
        let identity = try store.identityKeyPair(context: context)
        let stamp = UInt64(t.timeIntervalSince1970 * 1000)
        let signedID = nextID("signed_next")
        let signedKey = PrivateKey.generate()
        let signedSig = identity.privateKey.generateSignature(message: signedKey.publicKey.serialize())
        try store.storeSignedPreKey(try SignedPreKeyRecord(id: signedID, timestamp: stamp, privateKey: signedKey,
                                                           signature: signedSig), id: signedID, context: context)
        let kyberID = nextID("kyber_next")
        let kyberPair = KEMKeyPair.generate()
        let kyberSig = identity.privateKey.generateSignature(message: kyberPair.publicKey.serialize())
        try store.storeKyberPreKey(try KyberPreKeyRecord(id: kyberID, timestamp: stamp, keyPair: kyberPair, signature: kyberSig),
                                   id: kyberID, context: context)
        store.markLastResort(kyberID)
        store.setMeta("signed_at", String(Int(t.timeIntervalSince1970)))
        store.pruneSigned(keeping: signedID, now: t)
        return E2eKeysUpload(
            identityKey: identity.publicKey.serialize(),
            registrationID: try store.localRegistrationId(context: context),
            signedPrekey: E2eSignedKey(id: signedID, publicKey: signedKey.publicKey.serialize(), signature: signedSig),
            kyberLastResort: E2eSignedKey(id: kyberID, publicKey: kyberPair.publicKey.serialize(), signature: kyberSig),
            prekeys: try newPrekeys(Tuning.batch), kyberPrekeys: try newKyberPrekeys(Tuning.batch))
    }

    /// Одноразовые EC prekey: генерирует, кладёт в хранилище, отдаёт открытые для сервера.
    private func newPrekeys(_ count: Int) throws -> [E2ePrekey] {
        try (0..<count).map { _ in
            let id = nextID("prekey_next")
            let key = PrivateKey.generate()
            try store.storePreKey(try PreKeyRecord(id: id, privateKey: key), id: id, context: context)
            return E2ePrekey(id: id, publicKey: key.publicKey.serialize())
        }
    }

    /// Одноразовые Kyber prekey с подписью ключом identity: генерирует, кладёт в хранилище, отдаёт открытые.
    private func newKyberPrekeys(_ count: Int) throws -> [E2eSignedKey] {
        let identity = try store.identityKeyPair(context: context)
        let stamp = UInt64(now().timeIntervalSince1970 * 1000)
        return try (0..<count).map { _ in
            let id = nextID("kyber_next")
            let pair = KEMKeyPair.generate()
            let sig = identity.privateKey.generateSignature(message: pair.publicKey.serialize())
            try store.storeKyberPreKey(try KyberPreKeyRecord(id: id, timestamp: stamp, keyPair: pair, signature: sig),
                                       id: id, context: context)
            return E2eSignedKey(id: id, publicKey: pair.publicKey.serialize(), signature: sig)
        }
    }

    /// Следующий id ключа (24 бита, по кругу с 1).
    private func nextID(_ key: String) -> UInt32 {
        let next = ((UInt32(store.meta(key) ?? "") ?? 0) % 0xFFFFFF) + 1
        store.setMeta(key, String(next))
        return next
    }

    /// Короткий отпечаток конверта (как на Android: первые 32 hex SHA-256).
    static func digest(_ body: String) -> String {
        SHA256.hash(data: Data(body.utf8)).map { String(format: "%02x", $0) }.joined().prefix(32).description
    }

    /// Настройки частоты: порции ключей, порог пополнения, неделя и проверка сервера.
    private enum Tuning {
        /// Одноразовых в порции.
        static let batch = 40
        /// Меньше — пополнить.
        static let low = 20
        /// Signed prekey и last-resort Kyber — раз в неделю.
        static let rotate: TimeInterval = 7 * 86_400
        /// Повторная проверка сервера.
        static let recheck: TimeInterval = 600
    }
}
