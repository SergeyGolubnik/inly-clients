//
//  InlyIconButton.swift
//  Inly · Кит «Sova» · Компоненты (iOS) · Управление
//
//  Что делает: кнопка-иконка SF Symbol с обязательной подписью VoiceOver: простая (цвет наследуется), в рамке 36 × 32
//  (обмен языков) или приглушённая (вторичный цвет: удалить заметку).
//  Зачем: у иконки без подписи VoiceOver читает имя символа; подпись передаётся снаружи уже локализованной.
//  Связи: `InlySymbol`, `InlySize`; шапки «Разговора» и «Перевода», карточки (фаза 4).
//

import SwiftUI

/// Кнопка-иконка.
struct InlyIconButton: View {
    /// Вид кнопки.
    enum Style {
        /// Иконка без рамки, цвет от окружения (tint/foregroundStyle).
        case plain
        /// Иконка в системной рамке `.bordered`, 36 × 32.
        case bordered
        /// Иконка без рамки вторичного цвета.
        case muted
    }

    /// Имя SF Symbol (`InlySymbol.*`).
    let symbol: String
    /// Подпись VoiceOver (уже локализована).
    let accessibilityLabel: String
    /// Вид кнопки.
    var style: Style = .plain
    /// Действие.
    let action: () -> Void

    /// Кнопка по виду.
    var body: some View {
        switch style {
        case .plain:
            Button(action: action) { Image(sova: symbol) }
                .accessibilityLabel(accessibilityLabel)
        case .bordered:
            Button(action: action) {
                Image(sova: symbol).frame(width: InlySize.borderedIconWidth, height: InlySize.borderedIconHeight)
            }
            .buttonStyle(.bordered)
            .accessibilityLabel(accessibilityLabel)
        case .muted:
            Button(action: action) { Image(sova: symbol).foregroundStyle(InlyColor.secondaryStyle) }
                .accessibilityLabel(accessibilityLabel)
        }
    }
}

#if DEBUG
#Preview("Кнопка-иконка") {
    HStack(spacing: InlySpacing.xl) {
        InlyIconButton(symbol: InlySymbol.settings, accessibilityLabel: String("Settings")) {}
            .foregroundStyle(InlyColor.accent)
        InlyIconButton(symbol: InlySymbol.swapLanguages, accessibilityLabel: String("Swap"), style: .bordered) {}
        InlyIconButton(symbol: InlySymbol.swapLanguages, accessibilityLabel: String("Swap"), style: .bordered) {}
            .disabled(true)
        InlyIconButton(symbol: InlySymbol.removeItem, accessibilityLabel: String("Delete"), style: .muted) {}
    }
    .inlyPreviewCanvas()
}
#endif
