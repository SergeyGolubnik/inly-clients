//
//  DeveloperAppTokenSection.swift
//  Inly · Настройки: разделы разработчика (DEBUG)
//
//  Что делает: раздел «Токен приложения» режима сервера — поле APP_TOKEN владельца.
//  Зачем: токен владельца даёт безлимит на своём сервере; сохраняется в Keychain по смене фокуса, не на каждый
//  символ (ERR-0014).
//  Связи: DeveloperSettingsSections, SettingsViewModel (appTokenDraft, commitSecrets), InlySecureField,
//  SettingsSecretField, AccessibilityID.appTokenField.
//

#if DEBUG
import SwiftUI

/// Раздел токена владельца.
struct DeveloperAppTokenSection: View {
    /// Черновик токена.
    @Binding var draft: String
    /// Фокус полей секретов.
    var focusedSecret: FocusState<SettingsSecretField?>.Binding
    /// «Готово» на клавиатуре: сохранить черновик.
    let onSubmit: () -> Void

    /// Поле токена и пояснение.
    var body: some View {
        Section {
            InlySecureField(placeholder: L10n.Settings.backendAppTokenPlaceholder, text: $draft)
                .focused(focusedSecret, equals: .appToken)
                .onSubmit(onSubmit)
                .accessibilityIdentifier(AccessibilityID.appTokenField)
        } header: {
            Text(L10n.Settings.backendAppTokenHeader)
        } footer: {
            Text(L10n.Settings.backendAppTokenFooter)
        }
    }
}

#Preview("Токен владельца") {
    @Previewable @State var token = ""
    @Previewable @FocusState var focus: SettingsSecretField?
    Form {
        DeveloperAppTokenSection(draft: $token, focusedSecret: $focus, onSubmit: {})
    }
    .preferredColorScheme(.dark)
}
#endif
