//
//  InlyMeterBar.swift
//  Inly · Кит «Sova» · Компоненты (iOS) · Содержимое
//
//  Что делает: полоса-капсула остатка: трек белым α 0.08, заполнение акцентом (кораллом при предупреждении),
//  высота 8, ненулевой остаток виден минимум на 8 pt.
//  Зачем: полоса баланса в paywall (что осталось от последнего пополнения).
//  Связи: `InlyColor.progressTrack`, `InlySize.meterBar*`; paywall (фаза 4).
//

import SwiftUI

/// Полоса остатка.
struct InlyMeterBar: View {
    /// Доля заполнения 0…1.
    let fraction: CGFloat
    /// Предупреждение (низкий остаток): заполнение кораллом.
    var isWarning = false

    /// Трек и заполнение по ширине контейнера.
    var body: some View {
        GeometryReader { geometry in
            ZStack(alignment: .leading) {
                Capsule().fill(InlyColor.progressTrack)
                Capsule().fill(isWarning ? InlyColor.languageUser : InlyColor.accent)
                    .frame(width: max(fraction > 0 ? InlySize.meterBarMinVisible : 0, geometry.size.width * fraction))
            }
        }
        .frame(height: InlySize.meterBarHeight)
    }
}

#if DEBUG
#Preview("Полоса остатка") {
    VStack(spacing: InlySpacing.l) {
        InlyMeterBar(fraction: 0.72)
        InlyMeterBar(fraction: 0.01, isWarning: true)
        InlyMeterBar(fraction: 0)
    }
    .inlyCard()
    .inlyPreviewCanvas()
}
#endif
