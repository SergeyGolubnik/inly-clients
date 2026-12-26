//
//  SettingsMyDataSection.swift
//  Inly · Настройки: мои данные
//
//  Что делает: раздел «Мои данные» — удаление аккаунта с подтверждением и объяснением последствий.
//  Зачем: пользователь может удалить свой аккаунт в приложении; кнопка недоступна
//  владельцу и во время разговора или перевода (правило — у SettingsViewModel.canDeleteData).
//  Связи: SettingsScreen, SettingsViewModel (deleteState, canDeleteData, requestDeletion, confirmDeletion),
//  SettingsDeleteState+Display, InlyDestructiveFormRow.
//

import SwiftUI

/// Раздел «Мои данные».
struct SettingsMyDataSection: View {
    /// Подпись кнопки удаления (по состоянию удаления).
    let deleteTitle: String
    /// Удалять сейчас можно.
    let canDelete: Bool
    /// Показан диалог подтверждения.
    @Binding var isConfirmationPresented: Bool
    /// Касание кнопки удаления: показать подтверждение.
    let onDelete: () -> Void
    /// Удаление подтверждено.
    let onConfirm: () -> Void
    /// Аккаунт уже удалён, сохранилась только локальная переписка.
    var accountDeleted = false

    /// Кнопка удаления, диалог подтверждения, пояснение.
    var body: some View {
        Section {
            if accountDeleted {
                Text(L10n.Settings.dataDeleted)
            } else {
                InlyDestructiveFormRow(title: deleteTitle, symbol: InlySymbol.delete, action: onDelete)
                    .disabled(!canDelete)
                    .confirmationDialog(L10n.Settings.dataDeleteConfirmTitle, isPresented: $isConfirmationPresented,
                                        titleVisibility: .visible) {
                        Button(L10n.Settings.dataDelete, role: .destructive, action: onConfirm)
                        Button(L10n.Common.actionCancel, role: .cancel) {}
                    } message: {
                        Text(L10n.Settings.dataDeleteConfirmMessage)
                    }
            }
        } header: {
            Text(L10n.Settings.dataHeader).foregroundStyle(InlyColor.textSecondary)
        } footer: {
            Text(accountDeleted ? L10n.Settings.dataAfterDeletion : L10n.Settings.dataFooter).foregroundStyle(InlyColor.textSecondary)
        }
    }
}

#if DEBUG
#Preview("Мои данные") {
    @Previewable @State var confirm = false
    Form {
        SettingsMyDataSection(deleteTitle: SettingsViewModel.DeleteState.idle.buttonTitle, canDelete: true,
                              isConfirmationPresented: $confirm, onDelete: { confirm = true }, onConfirm: {})
    }
    .preferredColorScheme(.dark)
}

#Preview("Удаляю / ошибка") {
    @Previewable @State var confirm = false
    Form {
        SettingsMyDataSection(deleteTitle: SettingsViewModel.DeleteState.deleting.buttonTitle, canDelete: false,
                              isConfirmationPresented: $confirm, onDelete: {}, onConfirm: {})
        SettingsMyDataSection(deleteTitle: SettingsViewModel.DeleteState.failed(message: L10n.Paywall.errorUnavailable).buttonTitle,
                              canDelete: true, isConfirmationPresented: $confirm, onDelete: {}, onConfirm: {})
    }
    .preferredColorScheme(.dark)
}
#endif
