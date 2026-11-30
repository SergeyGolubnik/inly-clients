//
//  DeveloperStateSection.swift
//  Inly · Настройки: разделы разработчика (DEBUG)
//
//  Что делает: строка «Состояние» — настроено ли подключение («Готово» / «Не заполнено»).
//  Зачем: разработчик сразу видит, хватает ли введённых ключа или адреса для разговора.
//  Связи: DeveloperSettingsSections, SettingsViewModel+Developer (configurationStateText).
//

#if DEBUG
import SwiftUI

/// Раздел состояния настройки.
struct DeveloperStateSection: View {
    /// «Готово» / «Не заполнено».
    let stateText: String

    /// Строка «Состояние».
    var body: some View {
        Section {
            LabeledContent(L10n.Settings.stateTitle, value: stateText)
        }
    }
}

#Preview("Состояние") {
    Form {
        DeveloperStateSection(stateText: L10n.Settings.stateConfigured)
        DeveloperStateSection(stateText: L10n.Settings.stateNotConfigured)
    }
    .preferredColorScheme(.dark)
}
#endif
