//
//  PermissionState.swift
//  Inly · Ядро: разрешения
//
//  Что делает: состояние разрешения iOS (уведомления): не спрашивали, ограничено, разрешено, запрещено.
//  Зачем: пуш-уведомления (владелец 26.09, ADR-0018) — экраны и сервисы говорят о разрешении одним типом.
//  Связи: PushService, PushSystem, экраны настроек.
//

import Foundation

/// Состояние разрешения iOS.
enum PermissionState: String, Equatable {
    /// Ещё не спрашивали.
    case notDetermined
    /// Ограниченное (provisional).
    case limited
    /// Разрешено.
    case granted
    /// Запрещено пользователем.
    case denied

    /// Можно пользоваться (полностью или частично).
    var isUsable: Bool { self == .granted || self == .limited }
}
