//
//  LinkInfo.swift
//  Inly · Сервисы / Общение
//
//  Что делает: состояние ссылки `/c/<код>` с сервера (`GET /v1/links/:code` с токеном устройства): звонок или
//  приглашение, его состояние, имя пригласившего, `call_id` для ответа по ссылке в приложении.
//  Зачем: ссылка, открытая на iPhone с Совой, ведёт на экран ответа (звонок, роль `callee-by-link`) или «Добавить в
//  контакты?» (приглашение); владелец «Моего QR» узнаёт по ней, что код погашен (план §5, сценарии 4 и 5а).
//  Связи: BackendSessionClient+Contacts (разбор), CommunicationService, IncomingLinkViewModel, InviteViewModel.
//

import Foundation

/// Ссылка `/c/<код>` глазами приложения.
struct LinkInfo: Equatable {
    /// Вид ссылки.
    enum Kind: String, Equatable {
        /// Ссылка-звонок (`POST /v1/calls {link: true}`).
        case call
        /// Приглашение в контакты (`POST /v1/invites`).
        case contact
    }

    /// Код ссылки.
    let code: String
    /// Звонок или приглашение.
    let kind: Kind
    /// Состояние на сервере: `created|ringing|active|ended` у звонка, `open|redeemed` у приглашения.
    let state: String
    /// Имя пригласившего (из `StorageKeys.displayName` его устройства; после погашения — нет).
    let fromLabel: String?
    /// Звонок по ссылке для этого устройства (не звонящего) — для `POST /v1/calls/:id/answer`.
    let callID: String?
    /// Владелец приглашения видит id появившегося контакта.
    let contactID: String?
    /// Код для глаз «XXXX-XXXX».
    let displayCode: String?
    /// Личная многоразовая ссылка (C-0018): у владельца `contactID` — последний добавившийся.
    let reusable: Bool

    /// Ссылка из готовых значений (превью, тесты).
    init(code: String, kind: Kind, state: String, fromLabel: String? = nil, callID: String? = nil,
         contactID: String? = nil, displayCode: String? = nil,
         reusable: Bool = false) {
        self.code = code
        self.kind = kind
        self.state = state
        self.fromLabel = fromLabel
        self.callID = callID
        self.contactID = contactID
        self.displayCode = displayCode
        self.reusable = reusable
    }

    /// Ссылка из JSON сервера (`links.call.response` / `links.contact.response`); неизвестный вид — `nil`.
    init?(code: String, json object: [String: Any]) {
        guard let kind = (object["kind"] as? String).flatMap(Kind.init(rawValue:)) else { return nil }
        self.init(code: code, kind: kind, state: object["state"] as? String ?? "",
                  fromLabel: (object["from_label"] as? String).flatMap { $0.isEmpty ? nil : $0 },
                  callID: object["call_id"] as? String,
                  contactID: object["contact_id"] as? String,
                  displayCode: object["display_code"] as? String,
                  reusable: object["reusable"] as? Bool ?? false)
    }

    /// Приглашение уже погашено (владелец «Моего QR» спрашивает имя контакта и получает новый код).
    var isRedeemed: Bool { kind == .contact && state == "redeemed" }
}
