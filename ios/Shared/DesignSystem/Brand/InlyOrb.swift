//
//  InlyOrb.swift
//  Inly · Кит «Sova» · Бренд
//
//  Что делает: светящийся шар «как у Джарвиса» — ядро, свечение, сегментное кольцо и встречное внутреннее, волна от ядра
//  и дуга-радар; всё задаётся параметрами кадра (поворот, пульс ядра, волна, радар, яркость, цвет).
//  Зачем: решение владельца 25.09 — в машине шар, реагирующий на разговор (план `plans/2026-09-25-carplay-orb.md`).
//  Сам шар не анимируется: кадры по состоянию собирает `CarPlayOrbArtwork` (шаблоны CarPlay берут только картинки).
//  Тёмный контур кольца — шар читается и на светлой, и на тёмной теме машины.
//  Связи: CarPlayOrbArtwork, InlyColor (акцент, коралл пользователя, фон), InlySize.carPlayOrb.
//

import SwiftUI

/// Шар разговора (один кадр).
struct InlyOrb: View {
    /// Цвет свечения, колец и ядра.
    var tint: Color = InlyColor.accent
    /// Сторона квадрата.
    var size: CGFloat = InlySize.carPlayOrb
    /// Яркость 0…1.
    var intensity: Double = 1
    /// Поворот внешнего кольца (внутреннее — навстречу, в полтора раза быстрее).
    var rotation: Angle = .zero
    /// Масштаб ядра (дыхание, пульс).
    var pulse: CGFloat = 1
    /// Волна от ядра к краю, 0…1 (nil — без волны).
    var ripple: Double?
    /// Положение дуги-радара (nil — без радара).
    var sweep: Angle?

    /// Слои шара.
    var body: some View {
        ZStack {
            // Свечение.
            Circle().fill(RadialGradient(colors: [tint.opacity(0.55 * intensity), tint.opacity(0)], center: .center,
                                         startRadius: size * 0.08, endRadius: size * 0.5))
            // Тёмная подложка кольца: контур на светлой теме.
            ring(width: 0.78).stroke(InlyColor.screenBackground.opacity(0.45), lineWidth: size * 0.06)
            // Внешнее сегментное кольцо.
            ring(width: 0.78)
                .stroke(tint.opacity(0.95 * intensity),
                        style: StrokeStyle(lineWidth: size * 0.035, lineCap: .round, dash: [size * 0.13, size * 0.06]))
                .rotationEffect(rotation)
            // Внутреннее кольцо навстречу.
            ring(width: 0.56)
                .stroke(tint.opacity(0.75 * intensity), style: StrokeStyle(lineWidth: size * 0.018, dash: [size * 0.04, size * 0.05]))
                .rotationEffect(-rotation * 1.5)
            if let ripple {
                // Волна от ядра.
                ring(width: 0.3 + 0.62 * ripple).stroke(tint.opacity((1 - ripple) * 0.85 * intensity), lineWidth: size * 0.03)
            }
            if let sweep {
                // Дуга-радар.
                ring(width: 0.67).trim(from: 0, to: 0.2)
                    .stroke(tint, style: StrokeStyle(lineWidth: size * 0.05, lineCap: .round))
                    .rotationEffect(sweep)
            }
            // Ядро: белая сердцевина в цвете шара.
            Circle()
                .fill(RadialGradient(colors: [Color.white, tint, tint.opacity(0.25)], center: .center,
                                     startRadius: 0, endRadius: size * 0.17 * pulse))
                .frame(width: size * 0.34 * pulse, height: size * 0.34 * pulse)
                .opacity(0.55 + 0.45 * intensity)
        }
        .frame(width: size, height: size)
    }

    /// Окружность диаметром `width` доли стороны.
    private func ring(width: CGFloat) -> some Shape {
        Circle().inset(by: size * (1 - width) / 2)
    }
}

#if DEBUG
#Preview("Шар") {
    HStack(spacing: InlySpacing.l) {
        InlyOrb(intensity: 0.8)
        InlyOrb(tint: InlyColor.languageUser, rotation: .degrees(40), pulse: 1.15, ripple: 0.4)
        InlyOrb(rotation: .degrees(90), sweep: .degrees(120))
    }
    .padding()
    .background(InlyColor.screenBackground)
}
#endif
