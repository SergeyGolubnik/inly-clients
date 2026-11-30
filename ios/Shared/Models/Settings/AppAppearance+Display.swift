//
//  AppAppearance+Display.swift
//  Inly · Модели: настройки · Подписи
//
//  Что делает: подписи тем оформления для экрана настроек (через L10n).
//  Зачем: модель настроек не строит строк интерфейса (ADR-0009).
//  Связи: AppAppearance, SettingsAppearanceSection, L10n.
//

import Foundation

/// Подписи для экранов.
extension AppAppearance {
    /// Подпись темы в настройках.
    var title: String {
        switch self {
        case .system: return L10n.Settings.appearanceSystemTitle
        case .light: return L10n.Settings.appearanceLightTitle
        case .dark: return L10n.Settings.appearanceDarkTitle
        }
    }
}
