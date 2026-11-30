//
//  InlyOnboardingArtwork.swift
//  Inly · Кит «Sova» · Компоненты (iPhone)
//
//  Что делает: показывает рисунок страницы онбординга из ассетов кита — векторный PDF
//  (Shared/Resources/DesignSystem.xcassets/Onboarding) — квадратом нужной стороны.
//  Зачем: требование владельца 24.09 «все креативы — в Assets.xcassets»: рисунок можно заменить файлом, не трогая код.
//  Источник рисунков — кодовые сцены InlyOnboardingScene; PDF пересобирает генератор
//  GlassesVoiceTests/OnboardingArtworkExportTests (SOVA_EXPORT_ARTWORK=1).
//  Связи: OnboardingPageView (экран онбординга), InlyOnboardingScene.Scene, ImageResource каталога кита.
//

import SwiftUI

/// Рисунок сцены онбординга из ассетов кита, вписанный в квадрат `side × side`.
struct InlyOnboardingArtwork: View {
    /// Сцена онбординга, чей рисунок показать.
    let scene: InlyOnboardingScene.Scene
    /// Сторона квадрата рисунка, pt (зависит от высоты экрана, см. OnboardingScreen).
    let side: CGFloat

    /// Векторная картинка, растянутая на сторону квадрата без потери пропорций; для VoiceOver скрыта (декор).
    var body: some View {
        Image(scene.artwork)
            .resizable()
            .interpolation(.high)
            .scaledToFit()
            .frame(width: side, height: side)
            .accessibilityHidden(true)
    }
}

/// Рисунки сцен онбординга в ассетах кита.
extension InlyOnboardingScene.Scene {
    /// Векторный рисунок сцены (PDF в DesignSystem.xcassets/Onboarding).
    var artwork: ImageResource {
        switch self {
        case .people: return .onboardingPeople
        case .invite: return .onboardingInvite
        case .privacy: return .onboardingPrivacy
        case .video: return .onboardingVideo
        }
    }
}

#if DEBUG
#Preview("Рисунки онбординга из ассетов") {
    ScrollView {
        VStack(spacing: InlySpacing.l) {
            ForEach(InlyOnboardingScene.Scene.allCases, id: \.self) { scene in
                InlyOnboardingArtwork(scene: scene, side: InlySize.illustrationMin)
            }
        }
    }
    .inlyPreviewCanvas()
}
#endif
