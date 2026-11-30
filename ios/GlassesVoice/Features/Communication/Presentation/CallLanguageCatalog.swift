//
//  CallLanguageCatalog.swift
//  Inly · Общение · Отображение
//
//  Что делает: код языка звонка по коду языка интерфейса — без региона и письма («pt-BR» → «pt», «zh-Hans» → «zh»).
//  Зачем: серверу звонка нужен язык звонящего (`caller_lang`); выбора языков в приложении нет (ADR-025 — перевода в Inly
//  нет), поэтому язык звонка всегда язык интерфейса.
//  Связи: Localizer.languageCode; CallSetupViewModel, IncomingLinkViewModel, MessagesService.
//

import Foundation

/// Язык звонка.
enum CallLanguageCatalog {
    /// Код языка звонка по коду интерфейса: без региона и письма.
    static func code(forInterface code: String) -> String {
        // Первая часть кода («pt-BR» → «pt»).
        let base = code.split(separator: "-").first.map(String.init)?.lowercased() ?? code
        return base.isEmpty ? "en" : base
    }

    /// Мой язык по умолчанию — язык интерфейса.
    static var interfaceLanguage: String { code(forInterface: Localizer.languageCode) }
}
