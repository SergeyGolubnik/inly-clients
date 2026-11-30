//
//  SettingsMyDataSection.swift
//  Inly · Настройки: мои данные
//
//  Что делает: раздел «Мои данные» — «Удалить мои данные на сервере» с подтверждением; итог удаления — на кнопке.
//  Зачем: пользователь без аккаунта может стереть запись устройства, остаток и историю сессий; кнопка недоступна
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

    /// Кнопка удаления, диалог подтверждения, пояснение.
    var body: some View {
        Section {
            InlyDestructiveFormRow(title: deleteTitle, symbol: InlySymbol.delete, action: onDelete)
                .disabled(!canDelete)
                .confirmationDialog(L10n.Settings.dataDeleteConfirmTitle, isPresented: $isConfirmationPresented,
                                    titleVisibility: .visible) {
                    Button(L10n.Common.actionDelete, role: .destructive, action: onConfirm)
                    Button(L10n.Common.actionCancel, role: .cancel) {}
                } message: {
                    Text(L10n.Settings.dataDeleteConfirmMessage)
                }
        } header: {
            Text(L10n.Settings.dataHeader)
        } footer: {
            Text(L10n.Settings.dataFooter)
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
