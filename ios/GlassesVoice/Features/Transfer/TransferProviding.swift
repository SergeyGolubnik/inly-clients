//
//  TransferProviding.swift
//  Inly · Перенос на новый телефон · Экраны
//
//  Что делает: объявляет то, что нужно экранам переноса по QR, — приём на новом телефоне, отправку со старого и
//  стирание данных только этого телефона.
//  Зачем: экраны и их тесты не зависят от TransferService напрямую (C-0065, ADR-070) — в тестах подменяется
//  фальшивкой, а сам сервис остаётся нетронутым.
//  Связи: TransferService (боевая реализация), TransferReceiveViewModel, TransferSendViewModel.
//

import Foundation

/// Перенос по QR для экранов.
@MainActor
protocol TransferProviding {
    /// Новый телефон: QR — в `onQr`, этапы — в `onStage`; true — переписка импортирована.
    func receive(onQr: @escaping @MainActor @Sendable (String) -> Void,
                 onStage: @escaping @MainActor @Sendable (TransferStage) -> Void) async throws -> Bool
    /// Старый телефон: `qr` — строка сканера, этапы — в `onStage`.
    func send(qr: String, onStage: @escaping @MainActor (TransferStage) -> Void) async throws
    /// Стереть переписку и файлы только на этом телефоне (сервер не трогается).
    func eraseThisPhone()
}

/// Боевой сервис как источник для экранов.
extension TransferService: TransferProviding {}
