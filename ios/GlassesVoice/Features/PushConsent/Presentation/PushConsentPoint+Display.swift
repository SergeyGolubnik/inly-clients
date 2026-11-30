//
//  PushConsentPoint+Display.swift
//  Inly · Уведомления: лист согласия · Представление
//
//  Что делает: символ и текст каждого пункта листа согласия на уведомления.
//  Зачем: модели не строят UI-строк (ADR-0009); тексты — L10n.Push.
//  Связи: PushConsentPoint, InlySymbol, L10n.Push, PushConsentScreen.
//

import Foundation

/// Символ и текст пункта листа уведомлений.
extension PushConsentPoint {
    /// Символ SF Symbols пункта.
    var symbol: String {
        switch self {
        case .actions: return InlySymbol.call
        case .tips: return InlySymbol.guide
        case .news: return InlySymbol.notifications
        }
    }

    /// Текст пункта.
    var text: String {
        switch self {
        case .actions: return L10n.Push.consentPointActions
        case .tips: return L10n.Push.consentPointTips
        case .news: return L10n.Push.consentPointNews
        }
    }
}
