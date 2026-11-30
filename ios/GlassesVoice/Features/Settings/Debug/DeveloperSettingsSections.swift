//
//  DeveloperSettingsSections.swift
//  Inly · Настройки: разделы разработчика (DEBUG)
//
//  Что делает: собирает разделы разработчика — адрес сервера, токен владельца, состояние настройки, проба видео.
//  Зачем: владелец, 19.09 — пользователю ничего о сервере и ключах; разделы есть только в DEBUG-сборке и появляются
//  после семи касаний заголовка «Конфиденциальность».
//  Связи: SettingsScreen, SettingsViewModel (+Developer), Developer*Section, SettingsSecretField.
//

#if DEBUG
import SwiftUI

/// Разделы разработчика листа «Настройки».
struct DeveloperSettingsSections: View {
    /// Модель листа (привязки к настройкам и черновику токена).
    @Bindable var viewModel: SettingsViewModel
    /// Фокус поля секрета (живёт на экране).
    var focusedSecret: FocusState<SettingsSecretField?>.Binding

    /// Разделы сервера и пробы.
    var body: some View {
        DeveloperBackendURLSection(urlString: $viewModel.backendURLString, footer: viewModel.backendURLFooter)
        DeveloperAppTokenSection(draft: $viewModel.appTokenDraft, focusedSecret: focusedSecret,
                                 onSubmit: viewModel.commitSecrets)
        DeveloperStateSection(stateText: viewModel.configurationStateText)
        #if VIDEO_CALLS
        DeveloperVideoProbeSection()
        #endif
    }
}

#Preview("Разделы разработчика") {
    @Previewable @FocusState var focus: SettingsSecretField?
    Form {
        DeveloperSettingsSections(viewModel: SettingsViewModel(container: .preview()), focusedSecret: $focus)
    }
    .preferredColorScheme(.dark)
}
#endif
