//
//  AutoRestoreTests.swift
//  Inly · Тесты: автоматический возврат аккаунта
//
//  Что делает: проверяет, что ключ создаётся один раз, досылается после обрыва, заменяется после возврата, чужие и действующий ключи
//  не предлагаются и не стираются; связка iCloud хранит несколько аккаунтов; копию открывают оба ключа (C-0125, ADR-114).
//  Зачем: ошибка здесь лишает человека аккаунта.
//  Связи: AutoRestore, AutoKeyVault, BackupKeyStore, RecoveryRestoreViewModel.
//

import XCTest
@testable import GlassesVoice

/// Автоматический возврат поверх связки в памяти.
@MainActor
final class AutoRestoreTests: XCTestCase {
    /// Связка в памяти.
    private let vault = MemoryVault()
    /// Отметки в памяти.
    private let marks = MemoryMarks()
    /// Аккаунт телефона.
    private var account: String? = "phone-1"
    /// Имя владельца.
    private var ownerName = "Аня"
    /// Ответ сервера.
    private var status = 204
    /// Методы отправленных запросов.
    private var sent: [String] = []

    /// Первый запуск создаёт ключ, второй ничего не шлёт.
    func testCreatesOnce() async {
        let service = service()
        await service.ensure()
        await service.ensure()
        XCTAssertEqual(sent, ["PUT"])
        XCTAssertEqual(vault.keys.map(\.name), ["Аня"])
        XCTAssertTrue(service.found().isEmpty, "действующий аккаунт к возврату не предлагается")
    }

    /// Аккаунта ещё нет: ничего не создаётся.
    func testWaitsForAccount() async {
        account = nil
        await service().ensure()
        XCTAssertTrue(vault.keys.isEmpty)
        XCTAssertTrue(sent.isEmpty)
    }

    /// Ответ потерялся: ключ остаётся и уходит ещё раз тот же самый.
    func testResendsSameKeyAfterFailure() async {
        status = 500
        await service().ensure()
        let saved = vault.keys.map(\.id)
        XCTAssertEqual(saved.count, 1)
        status = 204
        await service().ensure()
        XCTAssertEqual(vault.keys.map(\.id), saved)
        XCTAssertEqual(marks.string(for: StorageKeys.Keychain.autoRecoveryId), saved.first)
    }

    /// Возврат: использованный ключ заменён своим, ключ другого аккаунта на месте.
    func testReplacesUsedKeyAndKeepsForeign() async throws {
        account = nil
        let used = key(1), foreign = key(2)
        vault.keys = [used, foreign]
        let service = service()
        XCTAssertEqual(service.found().count, 2)
        try await service.recover(used)
        XCTAssertFalse(vault.keys.contains(used))
        XCTAssertTrue(vault.keys.contains(foreign))
        XCTAssertEqual(vault.keys.count, 2)
        XCTAssertEqual(service.found(), [foreign])
    }

    /// Имя сменили: меняется только подпись, на сервер ничего не уходит.
    func testRenames() async {
        await service().ensure()
        let id = vault.keys.first?.id
        ownerName = "Анна"
        await service().ensure()
        XCTAssertEqual(vault.keys.first?.name, "Анна")
        XCTAssertEqual(vault.keys.first?.id, id)
        XCTAssertEqual(sent, ["PUT"])
    }

    /// Аккаунт ушёл на другой телефон: свой ключ стёрт, чужой остаётся.
    func testForgetsOnlyOwn() async {
        let foreign = key(2)
        vault.keys = [foreign]
        let service = service()
        await service.ensure()
        service.forget()
        XCTAssertEqual(vault.keys, [foreign])
    }

    /// Настоящая связка: несколько аккаунтов, обновление имени, удаление одного; обычные записи её не видят.
    func testKeychainVaultKeepsAccountsApart() {
        let base = "chat.inly.tests.\(UUID().uuidString)"
        let real = AutoKeyVault(service: AutoKeyVault.service(for: base))
        var first = key(1)
        let second = key(2)
        defer { real.remove(first.id); real.remove(second.id) }
        XCTAssertEqual(real.list(), [])
        XCTAssertTrue(real.save(first))
        XCTAssertTrue(real.save(second))
        first.name = "Новое имя"
        XCTAssertTrue(real.save(first))
        XCTAssertEqual(Set((real.list() ?? []).map(\.name)), ["Новое имя", "2"])
        // Удаление аккаунта убирает и ключ из связки iCloud, но только свой.
        let store = KeychainStore(service: base)
        store.set(first.id, for: StorageKeys.Keychain.autoRecoveryId)
        store.removeDeletedAccountKeys()
        XCTAssertEqual(real.list()?.map(\.id), [second.id])
        XCTAssertNil(store.string(for: StorageKeys.Keychain.autoRecoveryId))
    }

    /// Копию открывают оба ключа; новый телефон сохраняет обёртку записанной фразы.
    func testBothKeysOpenBackup() {
        let auto = BackupCrypto.phraseKey(Data(repeating: 1, count: 16)), phrase = BackupCrypto.phraseKey(Data(repeating: 2, count: 16))
        let old = backupKeys(), next = backupKeys()
        old.wrapWithPhrase(phrase)
        old.setAutoKey(auto)
        let wraps = old.wraps(), mbk = old.mbk()
        XCTAssertEqual(wraps.map(\.type), ["phrase", "auto"])
        XCTAssertEqual(old.unwrap(phraseKey: auto, wraps: wraps), mbk)
        XCTAssertEqual(old.unwrap(phraseKey: phrase, wraps: wraps), mbk)
        next.setAutoKey(BackupCrypto.phraseKey(Data(repeating: 3, count: 16)))
        next.adopt(mbk, wraps: wraps)
        XCTAssertEqual(next.mbk(), mbk)
        XCTAssertEqual(next.unwrap(phraseKey: phrase, wraps: next.wraps()), mbk)
        XCTAssertNil(next.unwrap(phraseKey: auto, wraps: next.wraps()))
    }

    /// Экран: возврат без фразы, итог о записанных словах не говорит; устаревший ключ объяснён.
    func testScreenReturnsWithoutPhrase() async {
        account = nil
        let used = key(1)
        vault.keys = [used]
        let model = RecoveryRestoreViewModel(provider: RecoveryPreviewProvider(), auto: service())
        await model.returnAccount(used)
        XCTAssertTrue(model.isDone)
        XCTAssertTrue(model.isAutomatic)
        let stale = RecoveryRestoreViewModel(provider: RecoveryPreviewProvider(), auto: service { _ in throw RecoveryFailure.invalid })
        await stale.returnAccount(used)
        XCTAssertFalse(stale.isDone)
        XCTAssertEqual(stale.message, L10n.Recovery.autoStale)
    }

    /// Сервис теста; `enter` — вход по секрету.
    private func service(enter: ((Data) async throws -> Void)? = nil) -> AutoRestore {
        AutoRestore(vault: vault, marks: marks, backupKeys: nil, deviceID: { self.account }, name: { self.ownerName },
                    send: { method, _, _ in
                        self.sent.append(method)
                        return self.status
                    },
                    enter: enter ?? { _ in self.account = "phone-1" })
    }

    /// Ключ из повторённого байта.
    private func key(_ seed: UInt8) -> AutoKey {
        let entropy = Data(repeating: seed, count: 16)
        return AutoKey(id: RecoveryPhrase.keys(entropy).recoveryID, entropy: entropy, name: "\(seed)",
                       savedAt: Date(timeIntervalSince1970: TimeInterval(seed)))
    }

    /// Ключи копии на своих записях.
    private func backupKeys() -> BackupKeyStore {
        let tag = UUID().uuidString
        let names = ["key", "wrap", "auto"].map { "tests.\($0).\(tag)" }
        addTeardownBlock { names.forEach { KeychainStore.set("", account: $0) } }
        return BackupKeyStore(keyAccount: names[0], wrapAccount: names[1], autoAccount: names[2])
    }
}

/// Связка в памяти.
private final class MemoryVault: AutoKeyStoring {
    /// Сохранённые ключи.
    var keys: [AutoKey] = []
    /// Все ключи.
    func list() -> [AutoKey]? { keys }
    /// Заменяет или добавляет.
    func save(_ key: AutoKey) -> Bool {
        keys.removeAll { $0.id == key.id }
        keys.append(key)
        return true
    }
    /// Стирает.
    func remove(_ id: String) { keys.removeAll { $0.id == id } }
}

/// Отметки телефона в памяти.
private final class MemoryMarks: SecureStoring {
    /// Значения.
    private var values: [String: String] = [:]
    /// Чтение.
    func string(for account: String) -> String? { values[account] }
    /// Запись; пустая строка стирает.
    func set(_ value: String, for account: String) { values[account] = value.isEmpty ? nil : value }
}
