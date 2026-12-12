//
//  E2eStore.swift
//  Inly · Сквозное шифрование
//
//  Что делает: хранит состояние Signal Protocol этого устройства — ключ identity, prekey, signed prekey, Kyber prekey,
//  сеансы и ключи identity собеседников — в SecureStoring (Keychain).
//  Зачем: libsignal сам ничего не хранит (C-0049, ADR-059); формат ключей хранилища — как на Android (E2eStore.kt).
//  Связи: пользуется E2eEngine; адресация — protocol/e2e.md. Доверие — «с первого раза» (TOFU), смена ключа
//  собеседника отмечается через `onIdentityChanged` (Ф5 — код безопасности).
//

import Foundation
import LibSignalClient

/// Хранилище Signal Protocol поверх SecureStoring.
final class E2eStore: IdentityKeyStore, PreKeyStore, SignedPreKeyStore, KyberPreKeyStore, SessionStore {
    /// Защищённое хранилище строк.
    private let secure: SecureStoring
    /// Ключ identity собеседника `name` сменился.
    var onIdentityChanged: (String) -> Void = { _ in }

    /// Запоминает защищённое хранилище строк.
    init(secure: SecureStoring) {
        self.secure = secure
    }

    // MARK: - Своё устройство

    /// Создаёт ключ identity и registration id, если их нет.
    func ensureIdentity() {
        guard secure.string(for: Key.identity) == nil else { return }
        secure.set(IdentityKeyPair.generate().serialize().base64EncodedString(), for: Key.identity)
        secure.set(String(UInt32.random(in: 1...16380)), for: Key.registration)
    }

    /// Ключ identity устройства из хранилища; nil в хранилище — ошибка `noIdentity`.
    func identityKeyPair(context: StoreContext) throws -> IdentityKeyPair {
        guard let data = load(Key.identity) else { throw E2eError.noIdentity }
        return try IdentityKeyPair(bytes: data)
    }

    /// Registration id устройства из хранилища; нет значения — ошибка `noIdentity`.
    func localRegistrationId(context: StoreContext) throws -> UInt32 {
        guard let text = secure.string(for: Key.registration), let id = UInt32(text) else { throw E2eError.noIdentity }
        return id
    }

    // MARK: - Собеседники

    /// Запоминает ключ identity собеседника; смена ключа отдаётся как `replacedExisting` и зовёт `onIdentityChanged`.
    func saveIdentity(_ identity: IdentityKey, for address: ProtocolAddress, context: StoreContext) throws -> IdentityChange {
        let key = Key.peer + "\(address.name).\(address.deviceId)"
        let now = identity.serialize().base64EncodedString()
        let before = secure.string(for: key)
        if before == now { return .newOrUnchanged }
        secure.set(now, for: key)
        guard before != nil else { return .newOrUnchanged }
        onIdentityChanged(address.name)
        return .replacedExisting
    }

    /// Доверие с первого раза: смена ключа не блокирует.
    func isTrustedIdentity(_ identity: IdentityKey, for address: ProtocolAddress, direction: Direction,
                           context: StoreContext) throws -> Bool { true }

    /// Ключ identity собеседника из хранилища; nil — ещё не виделись.
    func identity(for address: ProtocolAddress, context: StoreContext) throws -> IdentityKey? {
        try load(Key.peer + "\(address.name).\(address.deviceId)").map { try IdentityKey(bytes: $0) }
    }

    // MARK: - Prekey

    /// Одноразовый prekey по номеру; нет — ошибка `noKey`.
    func loadPreKey(id: UInt32, context: StoreContext) throws -> PreKeyRecord {
        guard let data = load(Key.prekey + "\(id)") else { throw E2eError.noKey(id) }
        return try PreKeyRecord(bytes: data)
    }

    /// Кладёт одноразовый prekey в хранилище.
    func storePreKey(_ record: PreKeyRecord, id: UInt32, context: StoreContext) throws {
        store(record.serialize(), Key.prekey + "\(id)")
    }

    /// Стирает одноразовый prekey после использования.
    func removePreKey(id: UInt32, context: StoreContext) throws {
        secure.set("", for: Key.prekey + "\(id)")
    }

    /// Signed prekey по номеру; нет — ошибка `noKey`.
    func loadSignedPreKey(id: UInt32, context: StoreContext) throws -> SignedPreKeyRecord {
        guard let data = load(Key.signed + "\(id)") else { throw E2eError.noKey(id) }
        return try SignedPreKeyRecord(bytes: data)
    }

    /// Кладёт signed prekey в хранилище и запоминает номер в списке.
    func storeSignedPreKey(_ record: SignedPreKeyRecord, id: UInt32, context: StoreContext) throws {
        store(record.serialize(), Key.signed + "\(id)")
        addID(Key.signedIndex, "\(id)")
    }

    /// Старые signed prekey (кроме текущего и предыдущего) больше не нужны.
    func pruneSigned(keeping current: UInt32, now: Date = Date()) {
        // 30 дней и всегда два последних: запоздавший первый конверт сеанса ещё расшифруется (ADR-068).
        let old = ids(Key.signedIndex).compactMap(UInt32.init).filter { $0 != current }.sorted().dropLast()
        for id in old {
            let stamp = load(Key.signed + "\(id)").flatMap { try? SignedPreKeyRecord(bytes: $0).timestamp } ?? 0
            guard now.timeIntervalSince1970 - Double(stamp) / 1000 > Key.signedKeep else { continue }
            secure.set("", for: Key.signed + "\(id)")
            removeID(Key.signedIndex, "\(id)")
        }
    }

    /// Kyber prekey по номеру; нет — ошибка `noKey`.
    func loadKyberPreKey(id: UInt32, context: StoreContext) throws -> KyberPreKeyRecord {
        guard let data = load(Key.kyber + "\(id)") else { throw E2eError.noKey(id) }
        return try KyberPreKeyRecord(bytes: data)
    }

    /// Кладёт Kyber prekey в хранилище.
    func storeKyberPreKey(_ record: KyberPreKeyRecord, id: UInt32, context: StoreContext) throws {
        store(record.serialize(), Key.kyber + "\(id)")
    }

    /// Kyber last-resort: не стирается после использования.
    func markLastResort(_ id: UInt32) {
        addID(Key.lastResort, "\(id)")
    }

    /// Одноразовый Kyber после использования стирается; last-resort остаётся.
    func markKyberPreKeyUsed(id: UInt32, signedPreKeyId: UInt32, baseKey: PublicKey, context: StoreContext) throws {
        guard !ids(Key.lastResort).contains("\(id)") else { return }
        secure.set("", for: Key.kyber + "\(id)")
    }

    // MARK: - Сеансы

    /// Сеанс Signal с адресом; nil — сеанса ещё нет.
    func loadSession(for address: ProtocolAddress, context: StoreContext) throws -> SessionRecord? {
        try load(sessionKey(address)).map { try SessionRecord(bytes: $0) }
    }

    /// Сеансы для всех адресов сразу; хоть одного нет — ошибка `noSession`.
    func loadExistingSessions(for addresses: [ProtocolAddress], context: StoreContext) throws -> [SessionRecord] {
        try addresses.map { address in
            guard let record = try loadSession(for: address, context: context) else { throw E2eError.noSession }
            return record
        }
    }

    /// Кладёт сеанс и запоминает номер устройства в списке `name`.
    func storeSession(_ record: SessionRecord, for address: ProtocolAddress, context: StoreContext) throws {
        store(record.serialize(), sessionKey(address))
        addID(Key.sessionIndex + address.name, "\(address.deviceId)")
    }

    /// Устройства собеседника `name`, с которыми есть сеанс.
    func sessionDevices(_ name: String) -> Set<UInt32> {
        Set(ids(Key.sessionIndex + name).compactMap(UInt32.init))
    }

    /// Есть ли сеанс с адресом.
    func hasSession(_ address: ProtocolAddress) -> Bool {
        load(sessionKey(address)) != nil
    }

    /// Стирает сеанс (устройство собеседника исчезло).
    func deleteSession(_ address: ProtocolAddress) {
        secure.set("", for: sessionKey(address))
        removeID(Key.sessionIndex + address.name, "\(address.deviceId)")
    }

    // MARK: - Служебное

    /// Строка состояния движка.
    func meta(_ key: String) -> String? { secure.string(for: Key.meta + key) }

    /// Записывает строку состояния движка.
    func setMeta(_ key: String, _ value: String) { secure.set(value, for: Key.meta + key) }

    /// Расшифрованное содержимое конверта `digest` (повтор ленты до квитанции).
    func plain(_ digest: String) -> Data? { load(Key.plain + digest) }

    /// Стирает расшифрованное (индекс почистится вытеснением).
    func forgetPlain(_ digest: String) {
        secure.set("", for: Key.plain + digest)
    }

    /// Запоминает расшифрованное; помнит последние `plainKeep`.
    func keepPlain(_ digest: String, _ value: Data) {
        store(value, Key.plain + digest)
        let all = ids(Key.plainIndex) + [digest]
        for old in all.dropLast(Key.plainKeep) { secure.set("", for: Key.plain + old) }
        secure.set(all.suffix(Key.plainKeep).joined(separator: ","), for: Key.plainIndex)
    }

    /// Запоминает содержимое своего сообщения под `keys` (client_id, id) на 7 дней — только для переотправки по запросу
    /// получателя (ADR-068). Индекс «ключ@время»: срок проверяется без чтения записей.
    func keepSent(_ keys: [String], _ value: Data, now: Date) {
        let t = Int(now.timeIntervalSince1970)
        for key in keys { secure.set("\(t):\(value.base64EncodedString())", for: Key.sent + key) }
        let all = ids(Key.sentIndex).filter { !keys.contains(String($0.split(separator: "@").first ?? "")) }
            + keys.map { "\($0)@\(t)" }
        let fresh = all.filter { t - (Int($0.split(separator: "@").last ?? "") ?? 0) <= Key.sentDays * 86_400 }
        let keep = Array(fresh.suffix(Key.sentKeep))
        for gone in all where !keep.contains(gone) {
            secure.set("", for: Key.sent + String(gone.split(separator: "@").first ?? ""))
        }
        secure.set(keep.joined(separator: ","), for: Key.sentIndex)
    }

    /// Содержимое своего сообщения по id или client_id; nil — нет или старше 7 дней.
    func sent(_ key: String, now: Date) -> Data? {
        guard let entry = secure.string(for: Key.sent + key), let colon = entry.firstIndex(of: ":"),
              let at = Int(entry[..<colon]),
              Int(now.timeIntervalSince1970) - at <= Key.sentDays * 86_400 else { return nil }
        return Data(base64Encoded: String(entry[entry.index(after: colon)...]))
    }

    /// Ключ хранилища сеанса с адресом (`name.device`).
    private func sessionKey(_ address: ProtocolAddress) -> String { Key.session + "\(address.name).\(address.deviceId)" }

    /// Данные по ключу из Keychain (base64 снова в байты).
    private func load(_ key: String) -> Data? { secure.string(for: key).flatMap { Data(base64Encoded: $0) } }

    /// Кладёт данные в Keychain под ключом (байты в base64).
    private func store(_ data: Data, _ key: String) { secure.set(data.base64EncodedString(), for: key) }

    /// Список номеров из индексной строки Keychain.
    private func ids(_ index: String) -> [String] {
        (secure.string(for: index) ?? "").split(separator: ",").map(String.init)
    }

    /// Добавляет номер в индексную строку, если его там нет.
    private func addID(_ index: String, _ id: String) {
        let list = ids(index)
        if !list.contains(id) { secure.set((list + [id]).joined(separator: ","), for: index) }
    }

    /// Убирает номер из индексной строки, если он там есть.
    private func removeID(_ index: String, _ id: String) {
        let list = ids(index)
        if list.contains(id) { secure.set(list.filter { $0 != id }.joined(separator: ","), for: index) }
    }

    /// Ключи хранилища (те же, что на Android).
    private enum Key {
        /// Ключ identity устройства.
        static let identity = "e2e.identity"
        /// Registration id устройства.
        static let registration = "e2e.registration"
        /// Префикс ключа identity собеседника.
        static let peer = "e2e.peer."
        /// Префикс одноразового prekey.
        static let prekey = "e2e.pk."
        /// Префикс signed prekey.
        static let signed = "e2e.spk."
        /// Список номеров signed prekey.
        static let signedIndex = "e2e.spk.index"
        /// Префикс Kyber prekey.
        static let kyber = "e2e.kpk."
        /// Список номеров Kyber last-resort.
        static let lastResort = "e2e.kpk.last"
        /// Префикс ключа сеанса.
        static let session = "e2e.sess."
        /// Префикс списка устройств с сеансом.
        static let sessionIndex = "e2e.sessidx."
        /// Префикс строки состояния движка.
        static let meta = "e2e.meta."
        /// Префикс расшифрованного содержимого конверта.
        static let plain = "e2e.plain."
        /// Список отпечатков расшифрованного.
        static let plainIndex = "e2e.plain.index"
        /// Сколько расшифрованных помнить (повтор ленты до квитанции).
        static let plainKeep = 300
        /// Содержимое своих сообщений для переотправки (C-0064).
        static let sent = "e2e.sent."
        /// Индекс «ключ@время» своих сообщений.
        static let sentIndex = "e2e.sent.index"
        /// Сколько ключей помнить (по два на сообщение).
        static let sentKeep = 600
        /// Срок хранения — как запрос повторной отправки на сервере.
        static let sentDays = 7
        /// Старые signed prekey живут 30 дней.
        static let signedKeep: TimeInterval = 30 * 86_400
    }
}

