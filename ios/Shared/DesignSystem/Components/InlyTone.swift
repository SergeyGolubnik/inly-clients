//
//  InlyTone.swift
//  Inly · Кит «Sova» · Компоненты
//
//  Что делает: тон компонента (акцент, язык пользователя, язык собеседника, предупреждение) и его цвет.
//  Зачем: чип, бейдж, баннер и кнопки принимают смысловой тон, а не произвольный цвет.
//  Связи: `InlyChip`, `InlyBadge`, `InlyInlineBanner`, `InlyPrimaryButtonStyle`, `InlyStatusText`.
//

import SwiftUI

/// Тон компонента.
enum InlyTone: CaseIterable, Hashable {
    /// Фирменный акцент.
    case accent
    /// Язык пользователя (коралл): низкий баланс, «Стоп» на часах.
    case user
    /// Язык собеседника (охра): чип «популярный».
    case other
    /// Системное предупреждение (оранжевый).
    case warning

    /// Цвет тона.
    var color: Color {
        switch self {
        case .accent: return InlyColor.accent
        case .user: return InlyColor.languageUser
        case .other: return InlyColor.languageOther
        case .warning: return InlyColor.warning
        }
    }
}
