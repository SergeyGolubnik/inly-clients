//
//  AppRootView.swift
//  Inly · Оболочка приложения
//
//  Что делает: корневой экран — вкладки (MainTabView) и модальные окна поверх них (`.appModals`); передаёт
//  RootViewModel появление экрана, смену настроек и темы, фазы сцены.
//  Зачем: только композиция (ADR-0009); логика — в RootViewModel, зависимости — из контейнера.
//  Связи: GlassesVoiceApp, AppContainer, RootViewModel, MainTabView, AppModalsModifier.
//

import SwiftUI

/// Корневой экран: вкладки и модальные окна.
struct AppRootView: View {
    /// Контейнер зависимостей.
    private let container: AppContainer
    /// Реакции корневого экрана.
    @State private var viewModel: RootViewModel
    /// Фаза сцены: лента сообщений и пуши — только у активной сцены.
    @Environment(\.scenePhase) private var scenePhase

    /// Корневой экран над контейнером.
    init(container: AppContainer) {
        self.container = container
        _viewModel = State(initialValue: RootViewModel(container: container))
    }

    /// Вкладки, модальные окна и реакции.
    var body: some View {
        MainTabView(container: container)
            .appModals(onboarding: container.onboarding, push: container.push)
            .onAppear { viewModel.appear() }
            // Онбординг закрыт — лист согласия на уведомления (26.09, ADR-0018).
            .onChange(of: container.onboarding.present) { wasPresented, isPresented in
                if wasPresented, !isPresented { viewModel.onboardingClosed() }
            }
            .onChange(of: viewModel.connectionSignature) { _, _ in viewModel.connectionChanged() }
            // Тема из настроек: как в системе, светлая или тёмная (владелец 16.10).
            .onChange(of: viewModel.appearance, initial: true) { _, _ in viewModel.applyAppearance() }
            .onChange(of: scenePhase, initial: true) { _, phase in
                viewModel.sceneChanged(isActive: phase == .active)
            }
    }
}

#if DEBUG
#Preview("Корень") {
    // Контейнер превью.
    let container = AppContainer.preview()
    AppRootView(container: container)
        .environment(container)
}
#endif
