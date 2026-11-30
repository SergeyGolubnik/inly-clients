//
//  InlyDaySeparator.swift
//  Inly · Дизайн-система · Общение
//
//  Что делает: разделитель ленты чата — капсула по центру с днём («Сегодня», «12 окт.») или «Новые сообщения».
//  Зачем: 2.0-B, Ф9 — лента «как в WhatsApp»: разделители дат и «новые сообщения» (владелец 12.10).
//  Связи: ContactChatScreen, InlyColor.
//

import SwiftUI

/// Разделитель ленты чата.
struct InlyDaySeparator: View {
    /// Текст (уже локализован).
    let title: String
    /// Выделить акцентом («Новые сообщения»).
    var highlighted = false

    /// Капсула по центру.
    var body: some View {
        Text(title)
            .inlyFont(.captionBold)
            .foregroundStyle(highlighted ? InlyColor.accent : InlyColor.textSecondary)
            .padding(.horizontal, InlySpacing.chipHorizontal)
            .padding(.vertical, InlySpacing.chipVertical)
            .background(InlyColor.surfaceCard, in: Capsule())
            .frame(maxWidth: .infinity)
            .padding(.vertical, InlySpacing.xs)
            .accessibilityAddTraits(.isHeader)
    }
}

#if DEBUG
#Preview("Разделитель дня") {
    VStack {
        InlyDaySeparator(title: String("Today"))
        InlyDaySeparator(title: String("New messages"), highlighted: true)
    }
    .inlyPreviewCanvas()
}
#endif
