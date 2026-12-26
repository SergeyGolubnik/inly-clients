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
    /// Окно блокировки кодом (C-0047).
    @State private var lockWindow = AppLockWindowPresenter()

    /// Корневой экран над контейнером.
    init(container: AppContainer) {
        self.container = container
        _viewModel = State(initialValue: RootViewModel(container: container))
    }

    /// Вкладки, модальные окна и реакции.
    var body: some View {
        MainTabView(container: container)
            .appModals(onboarding: container.onboarding, push: container.push)
            // Прокрутка пальцем убирает клавиатуру на всех экранах и листах (ERR-0392); чат и канал задают своё.
            .scrollDismissesKeyboard(.immediately)
            .onAppear { viewModel.appear() }
            // Онбординг закрыт — лист согласия на уведомления (26.09, ADR-0018).
            .onChange(of: container.onboarding.present) { wasPresented, isPresented in
                if wasPresented, !isPresented { viewModel.onboardingClosed() }
            }
            .onChange(of: viewModel.connectionSignature) { _, _ in viewModel.connectionChanged() }
            // Тема из настроек: как в системе, светлая или тёмная (владелец 16.10).
            .onChange(of: viewModel.appearance, initial: true) { _, _ in viewModel.applyAppearance() }
            .onChange(of: viewModel.reading) { _, _ in viewModel.applyAppearance() }
            .onChange(of: scenePhase, initial: true) { _, phase in
                viewModel.sceneChanged(isActive: phase == .active)
                // Блокировка (ADR-066): уход в фон запоминается, возврат блокирует по автоблокировке.
                if phase == .background { container.appLock.movedToBackground() }
                // Копия переписки раз в сутки (C-0065).
                if phase == .background { container.chatBackup.onBackground() }
                if phase == .active { container.appLock.movedToForeground() }
            }
            // Чат на экране: сигнал его SOS больше не нужен (ERR-0390).
            .task(id: visibleChatID) {
                if let visibleChatID { await MessageNotifications.silenceSos(of: visibleChatID) }
            }
            // Окно блокировки: экран кода или заставка в переключателе приложений, пока код задан.
            .onChange(of: lockWindowState, initial: true) { _, state in
                if state.visible {
                    lockWindow.show(AppLockOverlay(lock: container.appLock, isCovering: state.covering)
                        .environment(container).tint(InlyColor.accent))
                } else {
                    lockWindow.hide()
                }
            }
    }

    /// Чат, который человек видит сейчас: сцена активна и не закрыта кодом.
    private var visibleChatID: String? {
        scenePhase == .active && !container.appLock.isLocked ? container.messages.openChatID : nil
    }

    /// Нужно ли окно блокировки и закрывает ли оно приложение заставкой.
    private var lockWindowState: LockWindowState {
        // Сцена не активна — содержимое скрыто заставкой.
        let covering = container.appLock.isEnabled && scenePhase != .active
        return LockWindowState(visible: container.appLock.isLocked || covering, covering: covering)
    }
}

/// Состояние окна блокировки.
private struct LockWindowState: Equatable {
    /// Окно показано.
    let visible: Bool
    /// Сцена не активна.
    let covering: Bool
}

#if DEBUG
#Preview("Корень") {
    // Контейнер превью.
    let container = AppContainer.preview()
    AppRootView(container: container)
        .environment(container)
}
#endif
