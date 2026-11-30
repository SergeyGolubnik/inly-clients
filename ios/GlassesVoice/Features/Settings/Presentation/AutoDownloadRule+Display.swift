//
//  AutoDownloadRule+Display.swift
//  Inly · Настройки · Отображение
//
//  Что делает: подписи правил автозагрузки вложений («Wi‑Fi и сотовая», «Только Wi‑Fi», «Никогда»).
//  Зачем: модель не строит строк интерфейса (ADR-0009).
//  Связи: AutoDownloadRule, SettingsStorageScreen.
//

import Foundation

/// Подписи правил автозагрузки.
extension AutoDownloadRule {
    /// Подпись правила.
    var title: String {
        switch self {
        case .always: return L10n.Settings.storageAlways
        case .wifi: return L10n.Settings.storageWifi
        case .never: return L10n.Settings.storageNever
        }
    }
}
