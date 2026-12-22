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
    /// Ключ фразы после восстановления — до открытия копии.
    private var recoveredPhraseKey: Data?

    /// Хранилище на записях `keyAccount` / `wrapAccount` (тесты передают свои).
    init(keyAccount: String = StorageKeys.Keychain.backupKey, wrapAccount: String = StorageKeys.Keychain.backupPhraseWrap) {
        self.keyAccount = keyAccount
        self.wrapAccount = wrapAccount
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
        if account == StorageKeys.Keychain.backupKey || account == StorageKeys.Keychain.backupPhraseWrap {
            DeviceIdentity.shared.withAccountKeys { KeychainStore.set(value, account: account) }
        } else {
            KeychainStore.set(value, account: account)
        }
    }

    /// Обёртки для заголовка копии; фразы нет — пусто (копию не пишем).
    func wraps() -> [BackupWrap] {
        lock.withLock {
            guard let json = KeychainStore.get(account: wrapAccount), !json.isEmpty,
                  let wrapped = try? JSONDecoder().decode(WrappedKey.self, from: Data(json.utf8)) else { return [] }
            return [BackupWrap(type: BackupFile.wrapPhrase, iv: wrapped.iv, ct: wrapped.ct)]
        }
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
        wraps.filter { $0.type == BackupFile.wrapPhrase }
            .lazy.compactMap { BackupCrypto.unwrapMbk(phraseKey: phraseKey, wrapped: WrappedKey(iv: $0.iv, ct: $0.ct)) }.first
    }

    /// MBK как есть (без создания); nil — нет.
    func storedMbk() -> Data? {
        lock.withLock { KeychainStore.get(account: keyAccount).flatMap { Data(base64URL: $0) } }
    }
}
