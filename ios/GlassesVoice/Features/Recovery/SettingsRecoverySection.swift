//
//  SettingsRecoverySection.swift
//  Inly · Резервная фраза · Настройки
//
//  Что делает: раздел «Резервная фраза» сразу под «Блокировкой» — состояние («Не создана» / «Создана <дата>»),
//  «Создать фразу» или «Создать новую» вместе с «Выключить» и подтверждением выключения.
//  Зачем: C-0050, ADR-069 — фраза создаётся и выключается в Настройках, рядом с блокировкой приложения.
//  Связи: RecoverySettingsViewModel, SettingsScreen (поток создания — на весь экран), L10n.Recovery. Аналог на
//  Android — RecoverySettingsSection.kt.
//

import SwiftUI

/// Раздел «Резервная фраза».
struct SettingsRecoverySection: View {
    /// Состояние и команды раздела.
    @Bindable var viewModel: RecoverySettingsViewModel

    /// Состояние, кнопки и подтверждение «Выключить».
    var body: some View {
        Section {
            if viewModel.isLoading, viewModel.status == nil {
                ProgressView()
            } else {
                if !viewModel.statusText.isEmpty {
                    Label(viewModel.statusText, sova: InlySymbol.shield)
                        .inlyFont(.subheadline)
                }
                if viewModel.isEnabled {
                    Button(L10n.Recovery.settingsActionRecreate) { viewModel.startCreate() }
                    disableButton
                } else {
                    Button(L10n.Recovery.settingsActionCreate) { viewModel.startCreate() }
                }
            }
            if let errorText = viewModel.errorText {
                InlyStatusText(text: errorText, kind: .warning)
            }
        } header: {
            Text(L10n.Recovery.settingsHeader).foregroundStyle(InlyColor.textSecondary)
        } footer: {
            Text(viewModel.footer).foregroundStyle(InlyColor.textSecondary)
        }
    }

    /// «Выключить» с подтверждением: фраза перестаёт возвращать аккаунт.
    private var disableButton: some View {
        Button(L10n.Recovery.settingsActionDisable, role: .destructive) {
            viewModel.isDisableConfirmationPresented = true
        }
        .confirmationDialog(L10n.Recovery.settingsDisableTitle,
                            isPresented: $viewModel.isDisableConfirmationPresented, titleVisibility: .visible) {
            Button(L10n.Recovery.settingsActionDisable, role: .destructive) {
                Task { await viewModel.disable() }
            }
            Button(L10n.Common.actionCancel, role: .cancel) {}
        } message: {
            Text(L10n.Recovery.settingsDisableMessage)
        }
    }
}

#if DEBUG
#Preview("Настройки: резервная фраза") {
    Form {
        SettingsRecoverySection(viewModel: RecoverySettingsViewModel(provider: RecoveryPreviewProvider()))
    }
    .inlyFormBackdrop()
    .preferredColorScheme(.dark)
}
#endif
