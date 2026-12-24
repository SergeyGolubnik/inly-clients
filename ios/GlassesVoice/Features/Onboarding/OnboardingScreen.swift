//
//  OnboardingScreen.swift
//  Inly · Онбординг
//
//  Что делает: иллюстрированная инструкция из четырёх страниц — панель «Пропустить», листалка страниц и кнопка
//  «Далее/Начать»; на последней странице (когда задан `onRestore`) — «У меня есть резервная фраза» (C-0050, Ф4b), а
//  когда задан `onTransfer` — «Перенести с другого телефона» (C-0065, Ф4b).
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
    /// «У меня есть резервная фраза»: экран восстановления показывает AppModalsModifier; nil — кнопки нет.
    private let onRestore: (() -> Void)?
    /// «Перенести с другого телефона»: экран переноса показывает AppModalsModifier; nil — кнопки нет.
    private let onTransfer: (() -> Void)?

    /// Экран над сервисом онбординга; `onDone` закрывает лист, когда инструкция открыта из настроек, `onRestore` —
    /// восстановление учётной записи по фразе при первом входе, `onTransfer` — перенос с другого телефона (только
    /// первый показ).
    init(onboarding: OnboardingService, initialPage: OnboardingPage = .people, onDone: (() -> Void)? = nil,
         onRestore: (() -> Void)? = nil, onTransfer: (() -> Void)? = nil) {
        _viewModel = State(initialValue: OnboardingViewModel(onboarding: onboarding, initialPage: initialPage,
                                                             onDone: onDone))
        self.onRestore = onRestore
        self.onTransfer = onTransfer
    }

    /// Панель, страницы, кнопка «Далее/Начать» и кнопки восстановления и переноса на последней странице.
    var body: some View {
        // Кнопки восстановления и переноса — только на последней странице и только в первом показе.
        let showsRestore = onRestore != nil && viewModel.isLast
        let showsTransfer = onTransfer != nil && viewModel.isLast
        let showsSecond = showsRestore || showsTransfer
        return VStack(spacing: 0) {
            OnboardingTopBar(skipTitle: viewModel.skipTitle) {
                viewModel.skip(offersRestore: onRestore != nil || onTransfer != nil)
            }
            OnboardingPager(pages: viewModel.pages, selection: $viewModel.index) { height in
                OnboardingViewModel.illustrationSide(pageHeight: height,
                                                     isAccessibilitySize: dynamicTypeSize.isAccessibilitySize)
            }
            Button { viewModel.next() } label: { Text(viewModel.primaryTitle) }
                .buttonStyle(.inlyPrimary(.tall))
                .frame(maxWidth: InlySize.controlWidth)
                .padding(.horizontal, InlySpacing.screen)
                .padding(.bottom, showsSecond ? InlySpacing.s : InlySpacing.screen)
                .inlyReadableWidth()
                .accessibilityIdentifier(AccessibilityID.onboardingNext)
            if showsRestore, let onRestore {
                Button(L10n.Recovery.onboardingRestore, action: onRestore)
                    .buttonStyle(.inlyQuiet)
                    .padding(.horizontal, InlySpacing.screen)
                    .padding(.bottom, showsTransfer ? InlySpacing.s : InlySpacing.screen)
                    .inlyReadableWidth()
                    .accessibilityIdentifier(AccessibilityID.onboardingRestore)
            }
            if showsTransfer, let onTransfer {
                Button(L10n.Transfer.onboarding, action: onTransfer)
                    .buttonStyle(.inlyQuiet)
                    .padding(.horizontal, InlySpacing.screen)
                    .padding(.bottom, InlySpacing.screen)
                    .inlyReadableWidth()
            }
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
