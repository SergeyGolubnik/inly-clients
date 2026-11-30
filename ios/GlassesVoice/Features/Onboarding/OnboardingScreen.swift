//
//  OnboardingScreen.swift
//  Inly · Онбординг
//
//  Что делает: иллюстрированная инструкция из четырёх страниц — панель «Пропустить», листалка страниц и кнопка
//  «Далее/Начать»; состояние и команды — в OnboardingViewModel.
//  Зачем: владелец, 19.09 — показать один раз при первом запуске и снова из настроек («Как пользоваться
//  приложением»); четыре сцены «Контура» (C-0025), тексты — из файлов строк, в картинках текста нет.
//  Экран — только композиция подвью (ADR-0009).
//  Связи: AppModalsModifier (полноэкранный показ), OnboardingScreen (лист из настроек), OnboardingViewModel,
//  OnboardingTopBar, OnboardingPager, OnboardingService, AccessibilityID.
//

import SwiftUI

/// Экран онбординга.
struct OnboardingScreen: View {
    /// Состояние и команды онбординга.
    @State private var viewModel: OnboardingViewModel
    /// Размер шрифта системы (крупные размеры уменьшают рисунок).
    @Environment(\.dynamicTypeSize) private var dynamicTypeSize

    /// Экран над сервисом онбординга; `onDone` закрывает лист, когда инструкция открыта из настроек.
    init(onboarding: OnboardingService, initialPage: OnboardingPage = .people, onDone: (() -> Void)? = nil) {
        _viewModel = State(initialValue: OnboardingViewModel(onboarding: onboarding, initialPage: initialPage,
                                                             onDone: onDone))
    }

    /// Панель, страницы и кнопка «Далее/Начать».
    var body: some View {
        VStack(spacing: 0) {
            OnboardingTopBar(skipTitle: viewModel.skipTitle) { viewModel.finish() }
            OnboardingPager(pages: viewModel.pages, selection: $viewModel.index) { height in
                OnboardingViewModel.illustrationSide(pageHeight: height,
                                                     isAccessibilitySize: dynamicTypeSize.isAccessibilitySize)
            }
            Button { viewModel.next() } label: { Text(viewModel.primaryTitle) }
                .buttonStyle(.inlyPrimary(.tall))
                .frame(maxWidth: InlySize.controlWidth)
                .padding(.horizontal, InlySpacing.screen)
                .padding(.bottom, InlySpacing.screen)
                .inlyReadableWidth()
                .accessibilityIdentifier(AccessibilityID.onboardingNext)
        }
        .background(InlyColor.screenBackground)
    }
}

#if DEBUG
#Preview("Онбординг: первая страница") {
    OnboardingScreen(onboarding: AppContainer.preview().onboarding)
}

#Preview("Онбординг: последняя страница") {
    OnboardingScreen(onboarding: AppContainer.preview().onboarding, initialPage: .video)
}
#endif
