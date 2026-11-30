//
//  AppTab+Display.swift
//  Inly · Оболочка приложения · Отображение
//
//  Что делает: подпись, символ SF Symbols и идентификатор доступности каждой вкладки.
//  Зачем: вью вкладок не выбирает тексты и символы сама (ADR-0009: отображение enum — в Presentation); значения
//  прежние, идентификаторы из `AccessibilityID` не менять — на них UI-тесты (iPad).
//  Связи: AppTab, MainTabView, L10n, InlySymbol, AccessibilityID (Contracts).
//

import Foundation

/// Подписи и символы вкладок.
extension AppTab {
    /// Подпись вкладки на панели.
    var title: String {
        switch self {
        case .communication: return L10n.Chat.listTitle
        case .settings: return L10n.Common.screenSettings
        }
    }

    /// Символ вкладки на панели.
    var symbol: String {
        switch self {
        case .communication: return InlySymbol.tabCommunication
        case .settings: return InlySymbol.tabSettings
        }
    }

    /// Идентификатор кнопки вкладки для UI-тестов.
    var accessibilityID: String {
        switch self {
        case .communication: return AccessibilityID.tabCommunication
        case .settings: return AccessibilityID.tabSettings
        }
    }
}
