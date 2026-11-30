//
//  InlyBadge.swift
//  Inly · Кит «Sova» · Компоненты · Метки
//
//  Что делает: бейдж-капсула — caption2 bold, отступы 10/6, заливка тоном α 0.14, текст цветом тона.
//  Зачем: бейдж «LIVE» в шапке «Разговора» и подобные метки состояния.
//  Связи: `InlyTone`, `InlyOpacity.badgeFill`; «Разговор» (фаза 4).
//

import SwiftUI

/// Бейдж: `title` уже локализован вызывающим.
struct InlyBadge: View {
    /// Текст бейджа.
    let title: String
    /// Тон (цвет текста и заливки).
    var tone: InlyTone = .accent

    /// Капсула с текстом.
    var body: some View {
        Text(title)
            .inlyFont(.caption2Bold)
            .padding(.horizontal, InlySpacing.badgeHorizontal)
            .padding(.vertical, InlySpacing.badgeVertical)
            .background(tone.color.opacity(InlyOpacity.badgeFill), in: Capsule())
            .foregroundStyle(tone.color)
    }
}

#if DEBUG
#Preview("Бейдж") {
    HStack(spacing: InlySpacing.s) {
        InlyBadge(title: String("LIVE"))
        InlyBadge(title: String("BETA"), tone: .other)
    }
    .inlyPreviewCanvas()
}
#endif
