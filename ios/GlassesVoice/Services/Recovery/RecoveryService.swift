//
//  RecoveryService.swift
//  Inly · Резервная фраза
//
//  Что делает: резервная фраза телефона для экранов (C-0050, ADR-069): новая фраза (только на экран), состояние,
//  включение после проверки слов человеком, выключение, восстановление учётной записи по 12 словам.
//  Зачем: экраны (Настройки → «Резервная фраза», «Восстановить по фразе» при первом входе) не знают о ключах и сервере;
//  после восстановления — ключи E2E, профиль пушей и контакты заново.
//  Связи: BackendSessionClient+Recovery, RecoveryPhrase; создаёт AppContainer. Аналог на Android — RecoveryService.kt.
//

import Foundation

/// Резервная фраза.
@MainActor
final class RecoveryService {
    /// Клиент сервера Inly; nil — сессии нет (превью, тесты).
    private let client: () -> BackendSessionClient?
    /// Учётная запись восстановлена: ключи E2E, пуши, контакты.
    private let afterRecovery: () async -> Void
    /// Ключ копии переписки: обёртка ключом фразы (C-0065); nil — без копии (превью, тесты).
    private let backupKeys: BackupKeyStore?
    /// Фраза включена или заменена: копия получает новую обёртку.
    private let afterEnable: () async -> Void

    /// Запоминает, откуда брать клиент, и что делать после восстановления.
    init(client: @escaping () -> BackendSessionClient?, backupKeys: BackupKeyStore? = nil,
         afterEnable: @escaping () async -> Void = {}, afterRecovery: @escaping () async -> Void = {}) {
        self.client = client
        self.backupKeys = backupKeys
        self.afterEnable = afterEnable
        self.afterRecovery = afterRecovery
    }

    /// Новые 12 слов — только на экран; сервер узнает их проверку в `enable` после того, как человек их записал.
    func newPhrase() -> [String] {
        RecoveryPhrase.generate()
    }

    /// Включена ли фраза (экран настроек).
    func status() async throws -> RecoveryStatus {
        guard let backend = client() else { throw RecoveryFailure.failed }
        return try await backend.recoveryStatus()
    }

    /// Включить или заменить фразу (прежняя перестаёт работать).
    func enable(words: [String]) async throws {
        guard let backend = client() else { throw RecoveryFailure.failed }
        try await backend.enableRecovery(words: words)
        // Ключ копии под ключом новой фразы (энтропию телефон не хранит — считается сейчас и забывается).
        if case .valid(let entropy) = RecoveryPhrase.check(words) {
            backupKeys?.wrapWithPhrase(BackupCrypto.phraseKey(entropy))
            await afterEnable()
        }
    }

    /// Выключить фразу.
    func disable() async throws {
        guard let backend = client() else { throw RecoveryFailure.failed }
        try await backend.disableRecovery()
        backupKeys?.dropPhraseWrap()
    }

    /// Восстановить учётную запись по фразе `words` на этом телефоне. После успеха фраза погашена — предложить
    /// записать новую. Отказы — `RecoveryFailure`.
    func recover(words: [String]) async throws {
        guard case .valid(let entropy) = RecoveryPhrase.check(words) else { throw RecoveryFailure.badPhrase }
        try await recover(entropy: entropy)
    }

    /// Восстановить учётную запись по секрету: из фразы или из ключа автоматического возврата (C-0125).
    func recover(entropy: Data) async throws {
        guard let backend = client() else { throw RecoveryFailure.failed }
        try await backend.recoverAccount(entropy: entropy)
        backupKeys?.rememberRecovered(BackupCrypto.phraseKey(entropy))
        await afterRecovery()
    }
}
