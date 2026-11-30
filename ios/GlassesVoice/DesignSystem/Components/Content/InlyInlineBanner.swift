//
//  InlyInlineBanner.swift
//  Inly · Кит «Sova» · Компоненты (iOS) · Содержимое
//
//  Что делает: баннер-кнопка — иконка, текст, распорка и действие semibold; `.footnote` цветом тона, отступ 12,
//  заливка тоном α 0.12, радиус 14.
//  Зачем: «На счету 0,50 $ · Пополнить» под карточками разговора и перевода; идентификатор — снаружи.
//  Связи: `InlyTone`, `InlyOpacity.bannerFill`, `InlyRadius.banner`; баннер низкого баланса (фаза 4).
//

import SwiftUI

/// Встроенный баннер; тексты уже локализованы.
struct InlyInlineBanner: View {
    /// Имя SF Symbol иконки (скрыта от VoiceOver).
    let symbol: String
    /// Основной текст.
    let message: String
    /// Подпись действия справа.
    let actionTitle: String
    /// Тон (цвет текста и заливки).
    var tone: InlyTone = .user
    /// Действие при нажатии на баннер.
    let action: () -> Void

    /// Баннер как простая кнопка.
    var body: some View {
        Button(action: action) {
            HStack(spacing: InlySpacing.s) {
                Image(sova: symbol).accessibilityHidden(true)
                Text(message)
                Spacer()
                Text(actionTitle).fontWeight(.semibold)
            }
            .inlyFont(.footnote)
            .foregroundStyle(tone.color)
            .padding(InlySpacing.bannerPadding)
            .background(tone.color.opacity(InlyOpacity.bannerFill), in: RoundedRectangle(cornerRadius: InlyRadius.banner))
        }
        .buttonStyle(.plain)
    }
}

#if DEBUG
#Preview("Баннер") {
    VStack(spacing: InlySpacing.m) {
        InlyInlineBanner(symbol: InlySymbol.lowBalance, message: String("Balance $0.50"), actionTitle: String("Top up")) {}
        InlyInlineBanner(symbol: InlySymbol.lowBalance, message: String("Balance is empty"), actionTitle: String("Top up"), tone: .other) {}
    }
    .inlyPreviewCanvas()
}
#endif
