//
//  DeveloperBackendURLSection.swift
//  Inly · Настройки: разделы разработчика (DEBUG)
//
//  Что делает: раздел «Адрес backend» режима сервера — поле адреса и подсказка (или ошибка формата).
//  Зачем: разработчик направляет приложение на свой сервер; UI-тест проверяет, что без разблокировки поля нет.
//  Связи: DeveloperSettingsSections, SettingsViewModel+Developer (backendURLString, backendURLFooter), InlyURLField,
//  AccessibilityID.backendURLField.
//

#if DEBUG
import SwiftUI

/// Раздел адреса сервера.
struct DeveloperBackendURLSection: View {
    /// Адрес строкой, как введён.
    @Binding var urlString: String
    /// Подпись: откуда сервер или почему адрес не подходит.
    let footer: String

    /// Поле адреса и подпись.
    var body: some View {
        Section {
            InlyURLField(placeholder: L10n.Settings.backendUrlPlaceholder, text: $urlString)
                .accessibilityIdentifier(AccessibilityID.backendURLField)
        } header: {
            Text(L10n.Settings.backendUrlHeader)
        } footer: {
            Text(footer)
        }
    }
}

#Preview("Адрес сервера") {
    @Previewable @State var address = ""
    Form {
        DeveloperBackendURLSection(urlString: $address, footer: L10n.Settings.backendUrlFooter)
        DeveloperBackendURLSection(urlString: $address, footer: L10n.Settings.backendUrlInvalid)
    }
    .preferredColorScheme(.dark)
}
#endif
