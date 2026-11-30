//
//  ActiveInvite.swift
//  Inly · Сервисы / Общение
//
//  Что делает: действующее приглашение в контакты из списка «Мои приглашения» (`GET /v1/invites`): код, код для глаз
//  «XXXX-XXXX», ссылка, когда создано, когда перестанет действовать и имя, под которым приглашали.
//  Зачем: экран «Мои приглашения» показывает коды, которые ещё работают, и даёт отозвать лишние (H-0006).
//  Связи: BackendSessionClient+Contacts (разбор), InviteListViewModel, InviteListView.
//

import Foundation

/// Действующее приглашение (`ActiveInvite` протокола).
struct ActiveInvite: Sendable, Equatable, Identifiable {
    /// Код приглашения (8 символов, без дефиса).
    let code: String
    /// Код для ручного ввода «XXXX-XXXX».
    let displayCode: String
    /// Ссылка-приглашение (Universal Link и страница в браузере).
    let url: URL
    /// Когда приглашение создано.
    let createdAt: Date
    /// Когда приглашение перестанет действовать.
    let expiresAt: Date
    /// Имя, под которым приглашали; `nil` — без имени.
    let label: String?
    /// Личная многоразовая ссылка без срока (C-0018).
    let reusable: Bool

    /// Строка списка идентифицируется кодом.
    var id: String { code }

    /// Приглашение из готовых значений (заглушка, тесты).
    init(code: String, displayCode: String, url: URL, createdAt: Date, expiresAt: Date, label: String? = nil, reusable: Bool = false) {
        self.code = code
        self.displayCode = displayCode
        self.url = url
        self.createdAt = createdAt
        self.expiresAt = expiresAt
        self.label = label
        self.reusable = reusable
    }

    /// Приглашение из JSON сервера (`ActiveInvite` протокола); без кода, ссылки или сроков — `nil`.
    init?(json object: [String: Any]) {
        guard let code = object["code"] as? String, !code.isEmpty,
              let link = (object["url"] as? String).flatMap(URL.init(string:)),
              let createdAt = Self.date(object["created_at"]),
              let expiresAt = Self.date(object["expires_at"]) else { return nil }
        let label = (object["label"] as? String).flatMap { $0.isEmpty ? nil : $0 }
        self.init(code: code,
                  displayCode: (object["display_code"] as? String) ?? code,
                  url: link,
                  createdAt: createdAt,
                  expiresAt: expiresAt,
                  label: label,
                  reusable: object["reusable"] as? Bool ?? false)
    }

    /// Секунды Unix из JSON → дата; `null`/нет поля — `nil`.
    private static func date(_ value: Any?) -> Date? {
        (value as? NSNumber).map { Date(timeIntervalSince1970: $0.doubleValue) }
    }
}
