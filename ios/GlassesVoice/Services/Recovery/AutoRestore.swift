//
//  AutoRestore.swift
//  Inly · Services: автоматический возврат аккаунта
//
//  Что делает: держит у учётной записи ключ автоматического возврата (создаёт, обновляет имя, заменяет после возврата
//  или переноса) и возвращает аккаунт по найденному ключу.
//  Зачем: 12 слов никто не помнит; на новом телефоне достаточно одного нажатия (C-0125, ADR-114).
//  Связи: AutoKeyVault, RecoveryService, BackupKeyStore; protocol/recovery.md § «Автоматический возврат».
//  Аналог Android: AutoRestore.kt.
//

import Foundation
import Security

/// Ключ автоматического возврата этого телефона.
@MainActor
final class AutoRestore: AutoRestoring {
    /// Запрос с токеном устройства: метод, путь, тело → код ответа.
    typealias Send = (String, String, [String: Any]?) async throws -> Int

    /// Хранилище с копией в iCloud.
    private let vault: AutoKeyStoring
    /// Отметки телефона: чей ключ и согласован ли он с сервером.
    private let marks: SecureStoring
    /// Копия переписки открывается и этим ключом.
    private let backupKeys: BackupKeyStore?
    /// Учётная запись телефона; nil — ещё нет.
    private let deviceID: () -> String?
    /// Имя владельца для показа на новом телефоне.
    private let name: () -> String
    /// Запрос к серверу.
    private let send: Send
    /// Вход по секрету — тот же, что по фразе.
    private let enter: (Data) async throws -> Void
    /// Проход уже идёт: запуск и конец возврата зовут `ensure` почти вместе.
    private var running = false

    /// Возврат над хранилищем `vault` и сервером `send`.
    init(vault: AutoKeyStoring = AutoKeyVault(), marks: SecureStoring = KeychainStore(), backupKeys: BackupKeyStore?,
         deviceID: @escaping () -> String?, name: @escaping () -> String, send: @escaping Send,
         enter: @escaping (Data) async throws -> Void) {
        self.vault = vault
        self.marks = marks
        self.backupKeys = backupKeys
        self.deviceID = deviceID
        self.name = name
        self.send = send
        self.enter = enter
    }

    /// Найденные ключи без ключа действующего здесь аккаунта.
    func found() -> [AutoKey] {
        // Связка переживает переустановку: аккаунт, который и так здесь, возвращать не нужно.
        let own = deviceID() != nil && deviceID() == mark(StorageKeys.Keychain.autoRecoveryOwner)
            ? mark(StorageKeys.Keychain.autoRecoveryId) : nil
        return (vault.list() ?? []).filter { $0.id != own }
    }

    /// Вход по ключу, затем его замена своим.
    func recover(_ key: AutoKey) async throws {
        try await enter(key.entropy)
        // Использованный ключ сотрётся, когда его заменит новый.
        marks.set(key.id, for: StorageKeys.Keychain.autoRecoveryId)
        await ensure()
    }

    /// У учётной записи есть свой ключ в связке и на сервере; лишнего запроса, если всё уже так, нет.
    func ensure() async {
        guard !running, let owner = deviceID(), let keys = vault.list() else { return }
        running = true
        defer { running = false }
        let mine = keys.first { $0.id == mark(StorageKeys.Keychain.autoRecoveryId) }
        if var mine, mark(StorageKeys.Keychain.autoRecoveryOwner) == owner {
            guard mine.name != name() else { return }
            mine.name = name()
            _ = vault.save(mine)
        } else {
            await create(owner: owner, pending: keys.first { $0.id == mark(StorageKeys.Keychain.autoRecoveryPending) })
        }
    }

    /// Аккаунт ушёл на другой телефон: свой ключ больше никуда не ведёт.
    func forget() {
        for account in [StorageKeys.Keychain.autoRecoveryId, StorageKeys.Keychain.autoRecoveryPending] {
            if let id = mark(account) { vault.remove(id) }
            marks.set("", for: account)
        }
        marks.set("", for: StorageKeys.Keychain.autoRecoveryOwner)
        backupKeys?.setAutoKey(nil)
    }

    /// Новый ключ: сначала связка, потом сервер; прежний стирается последним.
    private func create(owner: String, pending: AutoKey?) async {
        let key: AutoKey
        if let pending {
            key = pending
        } else {
            guard let entropy = Self.randomSecret() else { return }
            key = AutoKey(id: RecoveryPhrase.keys(entropy).recoveryID, entropy: entropy, name: name(), savedAt: Date())
            marks.set(key.id, for: StorageKeys.Keychain.autoRecoveryPending)
            guard vault.save(key) else {
                // Хранить ключ негде: ключ прежнего телефона тоже больше не должен работать.
                _ = try? await send("DELETE", BackendEndpoint.accountRecoveryAuto, nil)
                return
            }
        }
        let keys = RecoveryPhrase.keys(key.entropy)
        let status = try? await send("PUT", BackendEndpoint.accountRecoveryAuto,
                                     ["recovery_id": keys.recoveryID, "verifier": keys.verifier])
        // Ответ мог потеряться уже после записи на сервере: ключ остаётся и уйдёт ещё раз при следующем запуске.
        guard let status, (200..<300).contains(status), deviceID() == owner else { return }
        let previous = mark(StorageKeys.Keychain.autoRecoveryId)
        marks.set(key.id, for: StorageKeys.Keychain.autoRecoveryId)
        marks.set(owner, for: StorageKeys.Keychain.autoRecoveryOwner)
        marks.set("", for: StorageKeys.Keychain.autoRecoveryPending)
        backupKeys?.setAutoKey(BackupCrypto.phraseKey(key.entropy))
        if let previous, previous != key.id { vault.remove(previous) }
        AppLog.trace(.talk, "авто-ключ: сохранён")
    }

    /// Отметка; пустая — nil.
    private func mark(_ account: String) -> String? {
        marks.string(for: account).flatMap { $0.isEmpty ? nil : $0 }
    }

    /// 16 случайных байт.
    private static func randomSecret() -> Data? {
        var bytes = [UInt8](repeating: 0, count: 16)
        return SecRandomCopyBytes(kSecRandomDefault, bytes.count, &bytes) == errSecSuccess ? Data(bytes) : nil
    }
}
