//
//  OnboardingTopBar.swift
//  Inly · Онбординг · Подвью
//
//  Что делает: верхняя панель онбординга — тихая кнопка «Пропустить» справа.
//  Зачем: пропустить инструкцию можно с любой страницы; идентификатор `onboardingSkip` нужен UI-тестам.
//  Связи: OnboardingScreen, `.inlyQuiet`, AccessibilityID.
//

import SwiftUI

/// Панель с кнопкой «Пропустить».
struct OnboardingTopBar: View {
    /// Подпись кнопки «Пропустить».
    let skipTitle: String
    /// Действие «Пропустить».
    let onSkip: () -> Void

    /// Кнопка справа с отступами панели.
    var body: some View {
        HStack {
            Spacer()
            Button(skipTitle, action: onSkip)
                .buttonStyle(.inlyQuiet)
                .inlyFont(.subheadline)
                .accessibilityIdentifier(AccessibilityID.onboardingSkip)
        }
        .padding(.horizontal, InlySpacing.xxl)
        .padding(.top, InlySpacing.l)
    }
}

#if DEBUG
#Preview("Панель онбординга") {
    OnboardingTopBar(skipTitle: L10n.Onboarding.actionSkip) {}
        .inlyPreviewCanvas()
}
#endif
