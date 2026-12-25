//
//  AutoRestoring.swift
//  Inly · Services: автоматический возврат аккаунта
//
//  Что делает: контракт автоматического возврата для экранов.
//  Зачем: модель экрана проверяется без связки ключей и сервера.
//  Связи: реализация — AutoRestore; пользуется RecoveryRestoreViewModel.
//

import Foundation

/// Автоматический возврат для экранов.
@MainActor
protocol AutoRestoring {
    /// Аккаунты, которые можно вернуть на этом телефоне, новые первыми; действующий здесь аккаунт не входит.
    func found() -> [AutoKey]
    /// Вернуть аккаунт; прежний телефон выйдет из него.
    func recover(_ key: AutoKey) async throws
}
