//
//  InlyCallControlButton.swift
//  Inly · Кит «Sova» · Компоненты · Общение
//
//  Что делает: круглая кнопка панели звонка `InlySize.callControl` (64 pt) с символом и подписью под ней; состояния —
//  обычная, включённая (заливка тоном) и «Завершить» (коралл); VoiceOver читает подпись и «выбрано».
//  Зачем: «Звук выкл.», «Динамик», «Завершить» (план §5 сценарий 5; доступность: кнопки звонка ≥ 44 pt).
//  Связи: InlyCallControlBar, CallActiveView; `InlyTone`, `InlySize.callControl`.
//

import SwiftUI

/// Кнопка панели звонка.
struct InlyCallControlButton: View {
    /// Вид кнопки.
    enum Style {
        /// Обычная (полупрозрачная заливка).
        case normal
        /// Включённая (например, «Звук выкл.» нажата).
        case on
        /// Завершить звонок (коралл).
        case end
    }

    /// Символ кнопки.
    let symbol: String
    /// Подпись под кнопкой (и для VoiceOver).
    let title: String
    /// Вид.
    var style: Style = .normal
    /// Нажатие.
    let action: () -> Void

    /// Круг с символом и подпись.
    var body: some View {
        Button(action: action) {
            VStack(spacing: InlySpacing.xs) {
                Image(sova: symbol)
                    .inlyFont(.screenTitle)
                    .foregroundStyle(foreground)
                    .frame(width: InlySize.callControl, height: InlySize.callControl)
                    .background(fill, in: Circle())
                Text(title)
                    .inlyFont(.caption)
                    .foregroundStyle(InlyColor.textSecondary)
                    .lineLimit(1)
                    .minimumScaleFactor(InlyScale.compactLabel)
            }
        }
        .buttonStyle(.plain)
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(title)
        .accessibilityAddTraits(style == .on ? [.isButton, .isSelected] : .isButton)
    }

    /// Заливка круга по виду.
    private var fill: Color {
        switch style {
        case .normal: return InlyColor.surfaceCardStroke
        case .on: return InlyColor.textPrimary
        case .end: return InlyColor.languageUser
        }
    }

    /// Цвет символа по виду.
    private var foreground: Color {
        switch style {
        case .normal: return InlyColor.textPrimary
        case .on: return InlyColor.screenBackground
        case .end: return InlyColor.onAccent
        }
    }
}

#if DEBUG
#Preview("Кнопка звонка") {
    HStack(spacing: InlySpacing.xxl) {
        InlyCallControlButton(symbol: InlySymbol.micSlash, title: String("Mute")) {}
        InlyCallControlButton(symbol: InlySymbol.speaker, title: String("Speaker"), style: .on) {}
        InlyCallControlButton(symbol: InlySymbol.phoneDown, title: String("End"), style: .end) {}
    }
    .inlyPreviewCanvas()
}
#endif
