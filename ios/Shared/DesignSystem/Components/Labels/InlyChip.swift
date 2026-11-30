//
//  InlyChip.swift
//  Inly · Кит «Sova» · Компоненты · Метки
//
//  Что делает: маленькая метка-капсула — caption2 semibold, отступы 8/3, заливка тоном α 0.18, текст цветом тона.
//  Зачем: чип «популярный» у пакета и будущие метки одного вида.
//  Связи: `InlyTone`, `InlyOpacity.chipFill`; paywall (фаза 4).
//

import SwiftUI

/// Чип: `title` уже локализован вызывающим.
struct InlyChip: View {
    /// Текст чипа.
    let title: String
    /// Тон (цвет текста и заливки).
    var tone: InlyTone = .other

    /// Капсула с текстом.
    var body: some View {
        Text(title)
            .inlyFont(.caption2Semibold)
            .padding(.horizontal, InlySpacing.chipHorizontal)
            .padding(.vertical, InlySpacing.chipVertical)
            .background(tone.color.opacity(InlyOpacity.chipFill), in: Capsule())
            .foregroundStyle(tone.color)
    }
}

#if DEBUG
#Preview("Чип") {
    HStack(spacing: InlySpacing.s) {
        ForEach(InlyTone.allCases, id: \.self) { tone in
            InlyChip(title: String("Popular"), tone: tone)
        }
    }
    .inlyPreviewCanvas()
}
#endif
