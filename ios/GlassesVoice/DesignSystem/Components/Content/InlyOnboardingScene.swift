//
//  InlyOnboardingScene.swift
//  Inly · Кит «Sova» · Иллюстрации (iPhone)
//
//  Что делает: сцены онбординга «Контура» — двое в незамкнутом круге, QR-код и звено ссылки, устройство с замком
//  в кольце, окно видео со звуковой волной; без текста, поэтому один рисунок на все языки. Рисуется в поле
//  300 × 300 pt (`InlySize.illustrationCanvas`), экран масштабирует его.
//  Зачем: креатив — часть кита (ADR-0009): геометрия рисунка живёт здесь, экран онбординга только выбирает сцену.
//  Векторные копии сцен в ассетах (DesignSystem.xcassets/Onboarding) делает генератор OnboardingArtworkExportTests.
//  Связи: OnboardingPageView (OnboardingPage+Display → Scene), InlyColor, InlySize, InlyRadius, InlySpacing, InlyOpacity,
//  InlySymbol.
//

import SwiftUI

/// Иллюстрация страницы онбординга.
struct InlyOnboardingScene: View {
    /// Сцена иллюстрации.
    enum Scene: CaseIterable {
        /// Свои рядом: двое внутри незамкнутого круга.
        case people
        /// Без номера и почты: QR-код и звено ссылки.
        case invite
        /// Переписка — у вас: устройство с замком в кольце.
        case privacy
        /// Голос и видео: окно видео и звуковая волна.
        case video
    }

    /// Какую сцену рисовать.
    let scene: Scene
    /// Рисовать ли свечение за сценой; генератор PDF (OnboardingArtworkExportTests) рисует его сам средствами
    /// Core Graphics — прозрачность градиента SwiftUI в PDF от ImageRenderer теряется.
    var showsGlow = true

    /// Радиусы радиального свечения: начало и край (край — половина поля рисунка).
    static let glowRadii = (start: CGFloat(10), end: CGFloat(150))

    /// Сцена в поле рисунка.
    var body: some View {
        GeometryReader { proxy in
            // Размеры и центр области рисунка.
            let w = proxy.size.width, h = proxy.size.height
            let c = CGPoint(x: w / 2, y: h / 2)
            ZStack {
                if showsGlow {
                    Circle()
                        .fill(RadialGradient(colors: [glow.opacity(InlyOpacity.glowCenter), glow.opacity(InlyOpacity.glowEdge)],
                                             center: .center, startRadius: Self.glowRadii.start,
                                             endRadius: Self.glowRadii.end))
                        .frame(width: InlySize.illustrationCanvas, height: InlySize.illustrationCanvas)
                        .position(c)
                }
                switch scene {
                case .people:
                    // Свои рядом: незамкнутый круг и двое внутри — свои всегда на виду, круг открыт для новых.
                    Circle()
                        .trim(from: 0.07, to: 0.93)
                        .stroke(InlyColor.accent, style: StrokeStyle(lineWidth: 6, lineCap: .round))
                        .frame(width: 246, height: 246)
                        .rotationEffect(.degrees(-90))
                        .position(c)
                    figure(fill: InlyColor.accent, size: 1).position(CGPoint(x: c.x - 44, y: c.y + 10))
                    figure(fill: InlyColor.surfaceCard, outline: InlyColor.accent, size: 0.86)
                        .position(CGPoint(x: c.x + 46, y: c.y + 26))
                case .invite:
                    // Без номера и почты: QR-код своей карточки и звено ссылки рядом.
                    RoundedRectangle(cornerRadius: InlyRadius.illustrationFrame)
                        .fill(InlyColor.surfaceCard)
                        .overlay(RoundedRectangle(cornerRadius: InlyRadius.illustrationFrame)
                            .stroke(InlyColor.surfaceCardStroke, lineWidth: 2))
                        .frame(width: 176, height: 176)
                        .position(CGPoint(x: c.x - 22, y: c.y - 12))
                    Image(sova: InlySymbol.qrcode)
                        .font(.system(size: 112, weight: .regular))
                        .foregroundStyle(InlyColor.accent)
                        .position(CGPoint(x: c.x - 22, y: c.y - 12))
                    badge(InlySymbol.link, size: 92).position(CGPoint(x: c.x + 88, y: c.y + 80))
                case .privacy:
                    // Переписка — у вас: кольцо вокруг устройства, на устройстве — замок.
                    Circle()
                        .stroke(InlyColor.accent, style: StrokeStyle(lineWidth: 5, lineCap: .round))
                        .frame(width: 238, height: 238)
                        .position(CGPoint(x: c.x - 14, y: c.y))
                    device().position(CGPoint(x: c.x - 14, y: c.y))
                    badge(InlySymbol.voiceLock, size: 78).position(CGPoint(x: c.x + 76, y: c.y + 84))
                case .video:
                    // Голос и видео: окно видео с кнопкой воспроизведения, под ним — звуковая волна.
                    RoundedRectangle(cornerRadius: InlyRadius.illustrationFrame)
                        .fill(InlyColor.surfaceCard)
                        .overlay(RoundedRectangle(cornerRadius: InlyRadius.illustrationFrame)
                            .stroke(InlyColor.accent, lineWidth: 3))
                        .frame(width: 224, height: 144)
                        .position(CGPoint(x: c.x, y: c.y - 30))
                    Image(sova: InlySymbol.playVoice)
                        .font(.system(size: 54, weight: .semibold))
                        .foregroundStyle(InlyColor.accent)
                        .position(CGPoint(x: c.x, y: c.y - 30))
                    bars(at: CGPoint(x: c.x, y: c.y + 84), color: InlyColor.accent)
                }
            }
        }
        // Рисунок без текста не зеркалится в арабском и иврите: круг и волна должны читаться одинаково (07.10).
        .environment(\.layoutDirection, .leftToRight)
    }

    /// Цвет свечения за сценой.
    var glow: Color { InlyColor.accent }

    /// Круглый значок с символом SF Symbols на акценте.
    private func badge(_ symbol: String, size: CGFloat) -> some View {
        ZStack {
            Circle().fill(InlyColor.accent).frame(width: size, height: size)
            Image(sova: symbol)
                .font(.system(size: size * 0.44, weight: .semibold))
                .foregroundStyle(InlyColor.onAccent)
        }
    }

    /// Силуэт человека: голова и плечи; `outline` — обводка по контуру карточки.
    private func figure(fill: Color, outline: Color? = nil, size: CGFloat) -> some View {
        VStack(spacing: -InlySpacing.xs) {
            Circle()
                .fill(fill)
                .overlay(outline.map { Circle().stroke($0, lineWidth: 4) })
                .frame(width: 56 * size, height: 56 * size)
            RoundedRectangle(cornerRadius: InlyRadius.illustrationBubble)
                .fill(fill)
                .overlay(outline.map { RoundedRectangle(cornerRadius: InlyRadius.illustrationBubble).stroke($0, lineWidth: 4) })
                .frame(width: 94 * size, height: 62 * size)
        }
    }

    /// Строки переписки на экране устройства.
    private func messageRows() -> some View {
        VStack(alignment: .leading, spacing: InlySpacing.m) {
            ForEach(Array([0.82, 0.58, 0.72].enumerated()), id: \.offset) { _, width in
                Capsule()
                    .fill(InlyColor.textSecondary)
                    .frame(width: 76 * width, height: 8)
            }
        }
    }

    /// Устройство с экраном: корпус, динамик сверху и строки переписки.
    private func device() -> some View {
        RoundedRectangle(cornerRadius: InlyRadius.illustrationDevice)
            .fill(InlyColor.surfaceCard)
            .overlay(RoundedRectangle(cornerRadius: InlyRadius.illustrationDevice)
                .stroke(InlyColor.surfaceCardStroke, lineWidth: 2))
            .overlay(alignment: .top) {
                Capsule()
                    .fill(InlyColor.textSecondary)
                    .frame(width: 34, height: 6)
                    .padding(.top, InlySpacing.m)
            }
            .overlay { messageRows() }
            .frame(width: 116, height: 188)
    }

    /// Столбики звуковой волны.
    private func bars(at point: CGPoint, color: Color) -> some View {
        HStack(alignment: .center, spacing: InlySpacing.xs) {
            ForEach(Array([18, 34, 52, 30, 44, 22].enumerated()), id: \.offset) { _, height in
                Capsule().fill(color).frame(width: 8, height: CGFloat(height))
            }
        }
        .position(point)
    }
}

#if DEBUG
#Preview("Сцены онбординга") {
    ScrollView {
        VStack(spacing: InlySpacing.screen) {
            ForEach(Array(InlyOnboardingScene.Scene.allCases.enumerated()), id: \.offset) { _, scene in
                InlyOnboardingScene(scene: scene)
                    .frame(width: InlySize.illustrationCanvas, height: InlySize.illustrationCanvas)
            }
        }
    }
    .inlyPreviewCanvas()
}
#endif
