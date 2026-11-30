//
//  SettingsViewModel+Developer.swift
//  Inly · Настройки: разделы разработчика (DEBUG)
//
//  Что делает: тексты и привязки разделов разработчика — адрес сервера и состояние настройки.
//  Зачем: владелец, 19.09 — пользователю ничего о сервере и ключах; эти разделы есть только в DEBUG-сборке и
//  открываются семью касаниями заголовка «Конфиденциальность». Тернарники текста живут в модели, не во вью.
//  Связи: SettingsViewModel, AppSettings, DeveloperSettingsSections.
//

#if DEBUG
import Foundation

/// Разделы разработчика листа «Настройки» (DEBUG).
extension SettingsViewModel {
    // MARK: - Сервер

    /// Адрес сервера строкой, как введён.
    var backendURLString: String {
        get { settings.backendURLString }
        set { settings.backendURLString = newValue }
    }

    /// Подпись под адресом: откуда сервер или почему адрес не подходит.
    var backendURLFooter: String {
        settings.backendURLString.isEmpty || settings.backendURL != nil ? L10n.Settings.backendUrlFooter
                                                                        : L10n.Settings.backendUrlInvalid
    }

    /// Состояние настройки: «Готово» / «Не заполнено».
    var configurationStateText: String {
        settings.backendURL != nil ? L10n.Settings.stateConfigured : L10n.Settings.stateNotConfigured
    }
}
#endif
