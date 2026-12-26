//
//  SettingsLockSection.swift
//  Inly · Блокировка: Настройки
//
//  Что делает: раздел «Блокировка»: выключатель «Код-пароль», при включённом — Face ID / Touch ID, «Автоблокировка»,
//  «Сменить код-пароль»; ввод кода — PinFlowScreen на весь экран.
//  Зачем: C-0047, ADR-066.
//  Связи: AppLockSettingsViewModel, PinEntryView; SettingsScreen. Аналог на Android — AppLockSettingsSection.kt.
//

import SwiftUI

/// Раздел «Блокировка».
struct SettingsLockSection: View {
    /// Состояние раздела.
    @State var viewModel: AppLockSettingsViewModel

    /// Строки раздела и ввод кода.
    var body: some View {
        // Блокировка приложения.
        let lock = viewModel.lock
        Section {
            Toggle(L10n.Settings.lockPasscode, isOn: Binding(get: { lock.isEnabled },
                                                             set: { viewModel.passcodeChanged($0) }))
                .accessibilityIdentifier("lock_passcode")
            if lock.isEnabled {
                if viewModel.isBiometricAvailable {
                    Toggle(L10n.Settings.lockBiometric, isOn: Binding(get: { lock.isBiometricEnabled },
                                                                      set: { lock.setBiometric($0) }))
                }
                Picker(L10n.Settings.lockAutoLock, selection: Binding(get: { lock.timeout },
                                                                      set: { lock.setTimeout($0) })) {
                    ForEach(AppLockTimeout.allCases) { Text($0.title).tag($0) }
                }
                Button(L10n.Settings.lockChange, action: viewModel.changePasscode)
            }
        } header: {
            Text(L10n.Settings.lockHeader).foregroundStyle(InlyColor.textSecondary)
        } footer: {
            Text(L10n.Settings.lockFooter).foregroundStyle(InlyColor.textSecondary)
        }
        .onAppear(perform: viewModel.appear)
    }
}

/// Ввод кода на весь экран (включить, сменить, выключить); показывает SettingsScreen над Form — у секции формы
/// `fullScreenCover` не срабатывает.
struct PinFlowScreen: View {
    /// Открытый ввод.
    let flow: PinFlow
    /// Раздел «Блокировка».
    let viewModel: AppLockSettingsViewModel

    /// Ввод кода и «Отмена».
    var body: some View {
        PinEntryView(title: flow.title, filled: flow.entered.count, message: flow.message,
                     isEnabled: !flow.isBusy, onDigit: viewModel.digit, onDelete: viewModel.delete) {
            Button(L10n.Common.actionCancel) { viewModel.flow = nil }
                .inlyFont(.subheadline)
                .foregroundStyle(InlyColor.textSecondary)
        }
    }
}

/// Подписи времени автоблокировки.
extension AppLockTimeout {
    /// Подпись.
    var title: String {
        switch self {
        case .immediate: L10n.Settings.lockTimeoutImmediate
        case .minute: L10n.Settings.lockTimeout1m
        case .fiveMinutes: L10n.Settings.lockTimeout5m
        case .hour: L10n.Settings.lockTimeout1h
        }
    }
}
