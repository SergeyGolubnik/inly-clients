//
// BackupKeyStore.swift
// Inly iOS · Services · Копия переписки
//
// Что делает: ключ копии MBK и его обёртка ключом фразы в Keychain (ThisDeviceOnly); ключ фразы после восстановления —
// только в памяти, до открытия копии (protocol/history-transfer.md § «Ключи»).
// Зачем: включить копию можно и после создания фразы без неё; фразу и энтропию телефон не хранит.
// Связи: KeychainStore, StorageKeys.Keychain, BackupService, RecoveryService; пара на Kotlin — BackupKeyStore.kt.
//

import Foundation

/// Ключ копии и обёртка.
final class BackupKeyStore: @unchecked Sendable {
    /// Замок: ключ читают из фоновой записи копии и из экрана фразы.
    private let lock = NSLock()
    /// Имя записи MBK.
    private let keyAccount: String
    /// Имя записи обёртки.
    private let wrapAccount: String
    /// Имя записи ключа автоматического возврата (C-0125).
    private let autoAccount: String
    /// Ключ фразы после восстановления — до открытия копии.
    private var recoveredPhraseKey: Data?

    /// Хранилище на записях `keyAccount` / `wrapAccount` (тесты передают свои).
    init(keyAccount: String = StorageKeys.Keychain.backupKey, wrapAccount: String = StorageKeys.Keychain.backupPhraseWrap,
         autoAccount: String = StorageKeys.Keychain.backupAutoKey) {
        self.keyAccount = keyAccount
        self.wrapAccount = wrapAccount
        self.autoAccount = autoAccount
    }

    /// MBK; нет — создаётся.
    func mbk() -> Data {
        lock.withLock {
            if let stored = KeychainStore.get(account: keyAccount).flatMap({ Data(base64URL: $0) }), stored.count == BackupCrypto.keyBytes {
                return stored
            }
            let fresh = BackupCrypto.newKey()
            save(fresh.base64URL, account: keyAccount)
            return fresh
        }
    }

    /// Взять MBK прежней копии (открыта копия прежнего телефона, новой фразы ещё нет).
    func adopt(_ mbk: Data) {
        lock.withLock { save(mbk.base64URL, account: keyAccount) }
    }

    /// Новая фраза: обернуть MBK её ключом и запомнить обёртку.
    func wrapWithPhrase(_ phraseKey: Data) {
        guard let wrapped = BackupCrypto.wrapMbk(phraseKey: phraseKey, mbk: mbk()),
              let json = try? JSONEncoder().encode(wrapped) else { return }
        lock.withLock { save(String(decoding: json, as: UTF8.self), account: wrapAccount) }
    }

    /// Фоновая копия могла начаться до удаления аккаунта. Не возвращать его ключи после очистки.
    private func save(_ value: String, account: String) {
        if [StorageKeys.Keychain.backupKey, StorageKeys.Keychain.backupPhraseWrap, StorageKeys.Keychain.backupAutoKey].contains(account) {
            DeviceIdentity.shared.withAccountKeys { KeychainStore.set(value, account: account) }
        } else {
            KeychainStore.set(value, account: account)
        }
    }

    /// Ключ автоматического возврата сменился; nil — его больше нет.
    func setAutoKey(_ key: Data?) {
        lock.withLock { save(key?.base64URL ?? "", account: autoAccount) }
    }

    /// Обёртки для заголовка копии: ключом фразы и ключом возврата; нет ни одной — копию не пишем.
    func wraps() -> [BackupWrap] {
        phraseWrap() + autoWrap()
    }

    /// Копия открыта на новом телефоне: оставить её ключ и обёртку фразы, если своей фразы ещё нет.
    func adopt(_ mbk: Data, wraps: [BackupWrap]) {
        guard phraseWrap().isEmpty else { return }
        adopt(mbk)
        // Авто-ключ фразу не гасит: записанные слова должны и дальше открывать копию.
        guard let phrase = wraps.first(where: { $0.type == BackupFile.wrapPhrase }),
              let json = try? JSONEncoder().encode(WrappedKey(iv: phrase.iv, ct: phrase.ct)) else { return }
        lock.withLock { save(String(decoding: json, as: UTF8.self), account: wrapAccount) }
    }

    /// MBK под ключом фразы.
    private func phraseWrap() -> [BackupWrap] {
        lock.withLock {
            guard let json = KeychainStore.get(account: wrapAccount), !json.isEmpty,
                  let wrapped = try? JSONDecoder().decode(WrappedKey.self, from: Data(json.utf8)) else { return [] }
            return [BackupWrap(type: BackupFile.wrapPhrase, iv: wrapped.iv, ct: wrapped.ct)]
        }
    }

    /// MBK под ключом возврата; обёртка каждый раз новая, поэтому смена MBK её не ломает.
    private func autoWrap() -> [BackupWrap] {
        let stored = lock.withLock { KeychainStore.get(account: autoAccount).flatMap { Data(base64URL: $0) } }
        guard let stored, stored.count == BackupCrypto.keyBytes,
              let wrapped = BackupCrypto.wrapMbk(phraseKey: stored, mbk: mbk()) else { return [] }
        return [BackupWrap(type: BackupFile.wrapAuto, iv: wrapped.iv, ct: wrapped.ct)]
    }

    /// Фраза выключена или учётная запись ушла на новый телефон: обёртка стирается, копия больше не пишется.
    func dropPhraseWrap() {
        lock.withLock { KeychainStore.set("", account: wrapAccount) }
    }

    /// Учётная запись восстановлена фразой: её ключ — в память до `takeRecoveredPhraseKey`.
    func rememberRecovered(_ phraseKey: Data) {
        lock.withLock { recoveredPhraseKey = phraseKey }
    }

    /// Есть ли ключ фразы восстановления, ещё не использованный.
    var hasRecoveredPhraseKey: Bool { lock.withLock { recoveredPhraseKey != nil } }

    /// Ключ фразы восстановления (один раз).
    func takeRecoveredPhraseKey() -> Data? {
        lock.withLock {
            defer { recoveredPhraseKey = nil }
            return recoveredPhraseKey
        }
    }

    /// Открыть MBK из обёрток копии ключом фразы.
    func unwrap(phraseKey: Data, wraps: [BackupWrap]) -> Data? {
        wraps.lazy.compactMap { BackupCrypto.unwrapMbk(phraseKey: phraseKey, wrapped: WrappedKey(iv: $0.iv, ct: $0.ct)) }.first
    }

    /// MBK как есть (без создания); nil — нет.
    func storedMbk() -> Data? {
        lock.withLock { KeychainStore.get(account: keyAccount).flatMap { Data(base64URL: $0) } }
    }
}
