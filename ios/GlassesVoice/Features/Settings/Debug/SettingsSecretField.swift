//
//  SettingsSecretField.swift
//  Inly · Настройки: разделы разработчика (DEBUG)
//
//  Что делает: поля секретов, между которыми ходит фокус клавиатуры (токен владельца).
//  Зачем: секреты сохраняются в Keychain при смене фокуса, «Готово» на клавиатуре и закрытии листа — не на каждый
//  символ (ERR-0014).
//  Связи: SettingsScreen (@FocusState), DeveloperAppTokenSection.
//

#if DEBUG
import Foundation

/// Поле секрета с фокусом.
enum SettingsSecretField: Hashable {
    /// Токен владельца (APP_TOKEN).
    case appToken
}
#endif
