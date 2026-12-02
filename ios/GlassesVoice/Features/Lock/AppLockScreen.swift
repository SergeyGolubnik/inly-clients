//
//  AppLockScreen.swift
//  Inly · Блокировка
//
//  Что делает: экран блокировки (ввод кода, Face ID / Touch ID, «Забыли код?») и заставка для переключателя
//  приложений, когда сцена не активна.
//  Зачем: C-0047, ADR-066 — переписка не видна, пока код не введён, и не видна в переключателе приложений.
//  Связи: AppLockViewModel, PinEntryView; показывает AppLockWindowPresenter в своём окне над листами приложения.
//  Аналог на Android — AppLockScreen.kt.
//

import SwiftUI

/// Окно блокировки: экран кода или заставка.
struct AppLockOverlay: View {
    /// Блокировка приложения.
    let lock: AppLock
    /// Сцена не активна (переключатель приложений).
    let isCovering: Bool

    /// Экран кода, пока заблокировано; иначе — заставка.
    var body: some View {
        if lock.isLocked {
            AppLockScreen(viewModel: AppLockViewModel(lock: lock), autoBiometric: !isCovering)
        } else {
            ZStack {
                InlyColor.screenBackground.ignoresSafeArea()
                Image(systemName: InlySymbol.lock)
                    .inlyFont(.heroDisplay)
                    .foregroundStyle(InlyColor.accent)
            }
        }
    }
}

/// Экран блокировки.
struct AppLockScreen: View {
    /// Ввод кода.
    @State var viewModel: AppLockViewModel
    /// Сразу спросить Face ID / Touch ID.
    let autoBiometric: Bool
    /// Открыто объяснение «Забыли код?».
    @State private var showsForgot = false

    /// Ввод кода и кнопки.
    var body: some View {
        PinEntryView(title: L10n.Lock.titleEnter, filled: viewModel.entered.count, message: viewModel.message,
                     isEnabled: viewModel.isEnabled, onDigit: viewModel.digit, onDelete: viewModel.delete) {
            if viewModel.showsBiometric {
                Button(L10n.Lock.actionBiometric, action: viewModel.biometric)
                    .inlyFont(.subheadline)
            }
            Button(L10n.Lock.actionForgot) { showsForgot = true }
                .inlyFont(.subheadline)
                .foregroundStyle(InlyColor.textSecondary)
        }
        .accessibilityIdentifier("app_lock")
        .task(id: autoBiometric) { if autoBiometric { viewModel.autoBiometric() } }
        .alert(L10n.Lock.actionForgot, isPresented: $showsForgot) {
            Button(L10n.Common.actionDone) {}
        } message: {
            Text(L10n.Lock.forgotMessage)
        }
    }
}

#if DEBUG
#Preview("Блокировка") {
    AppLockOverlay(lock: AppLock(defaults: UserDefaults(suiteName: "preview")!, secureStore: InMemorySecureStore()),
                   isCovering: false)
}

#Preview("Экран кода") {
    AppLockScreen(viewModel: AppLockViewModel(lock: AppLock(defaults: UserDefaults(suiteName: "preview")!,
                                                            secureStore: InMemorySecureStore())),
                  autoBiometric: false)
}
#endif
