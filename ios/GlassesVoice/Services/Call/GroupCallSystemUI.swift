//
//  GroupCallSystemUI.swift
//  Inly · Сервисы / Звонки
//
//  Что делает: добавляет к системным звонкам ответ из чата группы.
//  Зачем: нажатие «Войти» во время звона отвечает на существующий входящий, без второго звонка.
//  Связи: GroupCallRinger, CallKitBridge, FakeCallSystemUI.
//

import Foundation

/// Системные действия для звонка группы.
@MainActor
protocol GroupCallSystemUI: CallSystemUI {
    /// Направить действия по звонку делегату групповых звонков.
    func markGroup(_ id: UUID)
    /// Запросить ответ на уже показанный входящий звонок.
    func requestGroupAnswer(id: UUID) async throws
}
