//
//  CallShareText.swift
//  Inly · Звонок · Отображение
//
//  Что делает: текст ссылки для отправки на языке получателя («Присоединяйтесь к звонку в Inly…» / «Добавьте меня в
//  Inly…»): строка берётся из папки языка собеседника, а не интерфейса; нет перевода — английский.
//  Зачем: план «Общение» §5 сценарии 2 и 4 — собеседник читает приглашение на своём языке (`Localizer.string(_:language:)`).
//  Связи: Localizer, L10n (ключи `invite.share.*`), CallViewModel, InviteViewModel.
//

import Foundation

/// Тексты приглашений на языке получателя.
enum CallShareText {
    /// Ключ текста ссылки-звонка (`invite.share.callText`, аргумент — ссылка).
    static let callKey = "invite.share.callText"
    /// Ключ текста приглашения в контакты (`invite.share.contactText`, аргумент — ссылка).
    static let contactKey = "invite.share.contactText"

    /// Текст ссылки-звонка на языке `language`.
    static func call(_ url: URL, language: String) -> String {
        text(callKey, url: url, language: language)
    }

    /// Текст приглашения в контакты на языке `language`.
    static func contact(_ url: URL, language: String) -> String {
        text(contactKey, url: url, language: language)
    }

    /// Строка ключа на языке получателя с подставленной ссылкой.
    private static func text(_ key: String, url: URL, language: String) -> String {
        String(format: Localizer.string(key, language: bundleLanguage(language)), url.absoluteString)
    }

    /// Папка строк для кода языка звонка («pt» → «pt-BR», «zh» → «zh-Hans»).
    static func bundleLanguage(_ code: String) -> String {
        switch code {
        case "pt": return "pt-BR"
        case "zh": return "zh-Hans"
        default: return code
        }
    }
}
