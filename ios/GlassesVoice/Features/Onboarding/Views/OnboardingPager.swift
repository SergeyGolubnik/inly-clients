//
//  OnboardingPager.swift
//  Inly · Онбординг · Подвью
//
//  Что делает: листалка страниц онбординга с точками внизу; сторону рисунка каждой страницы считает переданное
//  замыкание по высоте страницы.
//  Зачем: экран только собирает панель, листалку и кнопку; номер страницы живёт в OnboardingViewModel.
//  Связи: OnboardingScreen, OnboardingPageView, OnboardingPage.
//

import SwiftUI
import UIKit

/// Листалка страниц онбординга.
struct OnboardingPager: View {
    /// Страницы по порядку.
    let pages: [OnboardingPage]
    /// Номер текущей страницы.
    @Binding var selection: Int
    /// Сторона рисунка по высоте страницы.
    let illustrationSide: (CGFloat) -> CGFloat

    /// Страницы с точками.
    var body: some View {
        TabView(selection: $selection) {
            ForEach(Array(pages.enumerated()), id: \.offset) { index, page in
                GeometryReader { proxy in
                    OnboardingPageView(page: page, side: illustrationSide(proxy.size.height))
                }
                .tag(index)
            }
        }
        .tabViewStyle(.page(indexDisplayMode: .always))
        .indexViewStyle(.page(backgroundDisplayMode: .always))
        .onAppear {
            // Системные точки по умолчанию белые — в светлой теме активная не видна (C-0026): цвета кита.
            let dots = UIPageControl.appearance()
            dots.currentPageIndicatorTintColor = InlyColor.pageDotCurrent
            dots.pageIndicatorTintColor = InlyColor.pageDot
        }
    }
}

#if DEBUG
#Preview("Листалка: первая страница") {
    OnboardingPager(pages: OnboardingPage.allCases, selection: .constant(0)) { _ in InlySize.illustrationCanvas }
        .inlyPreviewCanvas()
}

#Preview("Листалка: последняя страница") {
    OnboardingPager(pages: OnboardingPage.allCases, selection: .constant(OnboardingPage.allCases.count - 1)) { _ in
        InlySize.illustrationMin
    }
    .inlyPreviewCanvas()
}
#endif
