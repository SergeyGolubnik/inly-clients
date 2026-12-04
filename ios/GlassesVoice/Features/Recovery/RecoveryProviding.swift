//
//  RecoveryProviding.swift
//  Inly · Резервная фраза · Экраны
//
//  Что делает: объявляет то, что нужно экранам резервной фразы, — новая фраза, состояние на сервере, включение,
//  выключение и восстановление учётной записи.
//  Зачем: экраны и их тесты не зависят от RecoveryService напрямую (C-0050, ADR-069) — в тестах подменяется
//  фальшивкой, а сам сервис остаётся нетронутым.
//  Связи: RecoveryService (боевая реализация), RecoverySettingsViewModel, RecoveryRestoreViewModel. Аналог на
//  Android — RecoveryService.kt и его фальшивка в тестах.
//

import Foundation

/// Резервная фраза для экранов.
@MainActor
protocol RecoveryProviding {
    /// Новые 12 слов — только на экран.
    func newPhrase() -> [String]
    /// Состояние фразы на сервере.
    func status() async throws -> RecoveryStatus
    /// Включить или заменить фразу (прежняя перестаёт работать).
    func enable(words: [String]) async throws
    /// Выключить фразу.
    func disable() async throws
    /// Восстановить учётную запись по фразе.
    func recover(words: [String]) async throws
}

/// Боевой сервис как источник для экранов.
extension RecoveryService: RecoveryProviding {}
