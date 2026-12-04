//
//  RecoveryPreviewProvider.swift
//  Inly · Резервная фраза · Превью
//
//  Что делает: подменяет сервис резервной фразы в превью — слова из словаря и включённое состояние без сервера.
//  Зачем: превью экранов C-0050 не ходят в сеть (ADR-0009), а модели принимают любой `RecoveryProviding`.
//  Связи: RecoveryProviding, превью RecoveryCreateScreen, RecoveryRestoreScreen, SettingsRecoverySection.
//

import Foundation

#if DEBUG
/// Резервная фраза для превью.
@MainActor
struct RecoveryPreviewProvider: RecoveryProviding {
    /// Состояние фразы в превью.
    var state = RecoveryStatus(enabled: true, createdAt: Date(timeIntervalSince1970: 1_776_000_000))

    /// Первые слова словаря — как пример фразы.
    func newPhrase() -> [String] {
        Array(Bip39Words.all.prefix(RecoveryPhrase.wordCount))
    }

    /// Состояние из превью.
    func status() async throws -> RecoveryStatus {
        state
    }

    /// Включение в превью ничего не делает.
    func enable(words: [String]) async throws {}

    /// Выключение в превью ничего не делает.
    func disable() async throws {}

    /// Восстановление в превью ничего не делает.
    func recover(words: [String]) async throws {}
}
#endif
