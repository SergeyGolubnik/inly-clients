//
//  RecoveryStatus.swift
//  Inly · Резервная фраза
//
//  Что делает: состояние резервной фразы на сервере (`GET /v1/account/recovery`).
//  Зачем: экран Настроек показывает «создана …» или «не создана».
//  Связи: возвращает BackendSessionClient.recoveryStatus.
//

import Foundation

/// Состояние фразы на сервере.
struct RecoveryStatus: Equatable {
    /// Фраза включена.
    let enabled: Bool
    /// Когда создана; nil — выключена.
    let createdAt: Date?
    /// Когда сохранён ключ автоматического возврата; nil — его нет (C-0125).
    var autoCreatedAt: Date?
}
