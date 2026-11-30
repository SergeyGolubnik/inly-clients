//
//  InviteTicket.swift
//  Inly · Сервисы / Общение
//
//  Что делает: приглашение в контакты, выданное сервером (`POST /v1/invites`): код, код для глаз «XXXX-XXXX», ссылка
//  `https://inly.chat/c/<код>` и срок действия.
//  Зачем: «Мой QR», «Поделиться ссылкой» и «Отправить из контактов» показывают одну и ту же ссылку; ссылку формирует
//  только сервер (`INVITE_HOST`), приложение её не собирает.
//  Связи: BackendSessionClient+Contacts (разбор), InviteViewModel (QR и текст для отправки).
//

import Foundation

/// Приглашение в контакты.
struct InviteTicket: Equatable {
    /// Код приглашения (8 символов, без дефиса).
    let code: String
    /// Код для ручного ввода «XXXX-XXXX».
    let displayCode: String
    /// Ссылка-приглашение (Universal Link и страница в браузере).
    let url: URL
    /// Когда приглашение перестанет действовать.
    let expiresAt: Date?
    /// Личная многоразовая ссылка (C-0018, ADR-041): после погашения не гаснет.
    let reusable: Bool

    /// Приглашение из готовых значений (превью, тесты).
    init(code: String, displayCode: String, url: URL, expiresAt: Date? = nil, reusable: Bool = false) {
        self.code = code
        self.displayCode = displayCode
        self.url = url
        self.expiresAt = expiresAt
        self.reusable = reusable
    }

    /// Приглашение из JSON сервера (`invites.response`); без кода или ссылки — `nil`.
    init?(json object: [String: Any]) {
        guard let code = object["code"] as? String, let link = (object["url"] as? String).flatMap(URL.init(string:)) else { return nil }
        self.init(code: code, displayCode: object["display_code"] as? String ?? code, url: link,
                  expiresAt: ContactRecord.date(object["expires_at"]), reusable: object["reusable"] as? Bool ?? false)
    }
}
