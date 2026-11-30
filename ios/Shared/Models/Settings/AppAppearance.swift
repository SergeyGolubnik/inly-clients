//
//  AppAppearance.swift
//  Inly · Модели: настройки
//
//  Что делает: тема оформления приложения на iPhone — как в системе, светлая или тёмная.
//  Зачем: владелец 16.10 — «изначально делали под тёмную и светлую тему»: по умолчанию тема телефона (как сайт
//  inly.chat следует теме браузера), выбор — в Настройках. Значения `rawValue` — данные пользователей.
//  Связи: AppSettings (хранение), AppearanceApplier (окна приложения), SettingsAppearanceSection,
//  AppAppearance+Display (подписи).
//

import Foundation

/// Тема оформления.
enum AppAppearance: String, CaseIterable, Identifiable {
    /// Как в системе, светлая, тёмная.
    case system, light, dark

    /// Идентификатор для списков SwiftUI.
    var id: String { rawValue }
}
