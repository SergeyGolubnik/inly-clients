//
//  InlyLevelMeter.swift
//  Inly · Кит «Sova» · Компоненты (iOS) · Содержимое
//
//  Что делает: индикатор уровня микрофона — 5 столбиков шириной 3 и высотой 4 + 3·i; столбик i горит акцентом, когда
//  уровень ≥ (i+1)/5 × 0.8, иначе белым α 0.15; общая высота 16; скрыт от VoiceOver.
//  Зачем: видно, что микрофон слышит, в строке статуса переводчика.
//  Связи: `InlySize.level*`, `InlyColor.levelMeterInactive`; «Перевод» (фаза 4).
//

import SwiftUI

/// Индикатор уровня микрофона.
struct InlyLevelMeter: View {
    /// Уровень 0…1.
    let level: Double

    /// Ряд столбиков, выровненных по низу.
    var body: some View {
        HStack(alignment: .bottom, spacing: InlySpacing.xxxs) {
            ForEach(0..<InlySize.levelBarCount, id: \.self) { index in
                // Порог загорания столбика: равные доли уровня, последний горит на 80 %.
                let threshold = Double(index + 1) / Double(InlySize.levelBarCount)
                RoundedRectangle(cornerRadius: InlyRadius.meterBar)
                    .fill(level >= threshold * InlySize.levelMeterGain ? InlyColor.accent : InlyColor.levelMeterInactive)
                    .frame(width: InlySize.levelBarWidth, height: InlySize.levelBarBaseHeight + CGFloat(index) * InlySize.levelBarStep)
            }
        }
        .frame(height: InlySize.levelMeterHeight)
        .accessibilityHidden(true)
    }
}

#if DEBUG
#Preview("Уровень микрофона") {
    HStack(spacing: InlySpacing.xl) {
        InlyLevelMeter(level: 0)
        InlyLevelMeter(level: 0.35)
        InlyLevelMeter(level: 0.65)
        InlyLevelMeter(level: 1)
    }
    .inlyPreviewCanvas()
}
#endif
