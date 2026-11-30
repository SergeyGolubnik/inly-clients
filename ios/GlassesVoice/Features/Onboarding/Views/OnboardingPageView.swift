//
//  OnboardingPageView.swift
//  Inly · Онбординг · Подвью
//
//  Что делает: одна страница онбординга — рисунок заданной стороны, заголовок и текст; прокручивается на малых
//  экранах и при крупном шрифте.
//  Зачем: рисунок верстается в 300 pt и уменьшается на короткой странице (аудит 19.09); декоративный — скрыт от
//  VoiceOver. Место внизу оставлено под точки страниц. Заголовок и текст — плоско в одном столбце с рисунком, а не
//  InlyHeroTitle(.page): вложенный столбец сдвигает рисунок на доли пикселя на длинных страницах (немецкий, обход
//  24.09).
//  Связи: OnboardingPager, OnboardingPage(+Display), InlyOnboardingArtwork (рисунок из ассетов), InlyScale, InlySize,
//  InlySpacing, InlyColor.
//

import SwiftUI

/// Страница онбординга: рисунок, заголовок, текст.
struct OnboardingPageView: View {
    /// Страница.
    let page: OnboardingPage
    /// Сторона рисунка на этой странице, pt.
    let side: CGFloat

    /// Прокручиваемая страница.
    var body: some View {
        ScrollView(showsIndicators: false) {
            VStack(spacing: InlySpacing.xxxl) {
                InlyOnboardingArtwork(scene: page.scene, side: side)
                    .padding(.top, InlySpacing.s)
                Text(page.title)
                    .inlyFont(.pageTitle)
                    .minimumScaleFactor(InlyScale.pageTitle)
                    .multilineTextAlignment(.center)
                Text(page.text)
                    .inlyFont(.body)
                    .foregroundStyle(InlyColor.secondaryStyle)
                    .multilineTextAlignment(.center)
                    .padding(.horizontal, InlySpacing.s)
            }
            .frame(maxWidth: .infinity)
            .padding(.horizontal, InlySpacing.screen)
            // Место под точки страниц поверх низа страницы.
            .padding(.bottom, InlySpacing.pageDotsInset)
            .inlyReadableWidth()
        }
    }
}

#if DEBUG
#Preview("Страница: свои рядом") {
    OnboardingPageView(page: .people, side: InlySize.illustrationCanvas)
        .inlyPreviewCanvas()
}

#Preview("Страница: голос и видео, малый рисунок") {
    OnboardingPageView(page: .video, side: InlySize.illustrationMin)
        .inlyPreviewCanvas()
}
#endif
