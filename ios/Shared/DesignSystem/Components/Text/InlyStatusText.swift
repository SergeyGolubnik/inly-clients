//
//  InlyStatusText.swift
//  Inly · Кит «Sova» · Компоненты · Текст
//
//  Что делает: строка статуса — статус разговора по центру (`.subheadline` на iPhone, `.footnote` вторичным на часах)
//  или статус настройки (`.footnote` акцентом «готово» / оранжевым «не настроено»).
//  Зачем: одна строка статуса для iPhone и часов; идентификатор доступности задаёт вызывающий снаружи.
//  Связи: `InlyColor`; «Разговор», часы (фаза 4).
//

import SwiftUI

/// Строка статуса; `text` уже локализован вызывающим.
struct InlyStatusText: View {
    /// Вид статуса.
    enum Kind {
        /// Статус разговора на iPhone: `.subheadline`, по центру, основной цвет.
        case session
        /// Статус на часах: `.footnote`, по центру, вторичный цвет.
        case compact
        /// Настройка в порядке: `.footnote`, акцент.
        case ok
        /// Настройка требует внимания: `.footnote`, оранжевый.
        case warning
    }

    /// Текст статуса.
    let text: String
    /// Вид статуса.
    var kind: Kind = .session

    /// Текст с кеглем, цветом и выравниванием вида.
    var body: some View {
        switch kind {
        case .session:
            Text(text).inlyFont(.subheadline).multilineTextAlignment(.center)
        case .compact:
            Text(text).inlyFont(.footnote).foregroundStyle(InlyColor.secondaryStyle).multilineTextAlignment(.center)
        case .ok:
            Text(text).inlyFont(.footnote).foregroundStyle(InlyColor.accent)
        case .warning:
            Text(text).inlyFont(.footnote).foregroundStyle(InlyColor.warning)
        }
    }
}

#if DEBUG
#Preview("Статус") {
    VStack(spacing: InlySpacing.m) {
        InlyStatusText(text: String("Listening…"))
        InlyStatusText(text: String("Tap to talk"), kind: .compact)
        InlyStatusText(text: String("Server · ready"), kind: .ok)
        InlyStatusText(text: String("Not configured"), kind: .warning)
    }
    .inlyPreviewCanvas()
}
#endif
