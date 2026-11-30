//
//  BlockRecord.swift
//  Inly · Сервисы / Общение
//
//  Что делает: запись «Заблокированных» с сервера (`GET /v1/blocks`): контакт или гость по ссылке (на 24 ч), когда
//  заблокирован и до какого времени.
//  Зачем: блок живёт на сервере (переживает переустановку, действует для ссылок, Guideline 1.2); экран
//  «Заблокированные» показывает и гостей («Гость по ссылке · дата · блок на 24 ч», план §5 сценарий 8).
//  Связи: BackendSessionClient+Contacts (разбор), CommunicationService, BlockedContactsViewModel.
//

import Foundation

/// Блокировка.
struct BlockRecord: Identifiable, Equatable {
    /// Кого заблокировали.
    enum Kind: String, Equatable {
        /// Контакт Совы.
        case contact
        /// Гость по ссылке (браузер; блок на 24 ч).
        case guest
    }

    /// Идентификатор записи (для `DELETE /v1/blocks/:id`).
    let id: String
    /// Контакт или гость.
    let kind: Kind
    /// Контакт, если блок по контакту.
    let contactID: String?
    /// Когда заблокирован.
    let createdAt: Date?
    /// До какого времени (у гостя); `nil` — бессрочно.
    let expiresAt: Date?

    /// Запись из готовых значений (превью, тесты).
    init(id: String, kind: Kind, contactID: String? = nil, createdAt: Date? = nil, expiresAt: Date? = nil) {
        self.id = id
        self.kind = kind
        self.contactID = contactID
        self.createdAt = createdAt
        self.expiresAt = expiresAt
    }

    /// Запись из JSON сервера (`blocks.response`); без `id` или с неизвестным видом — `nil`.
    init?(json value: Any?) {
        guard let object = value as? [String: Any], let id = object["id"] as? String,
              let kind = (object["kind"] as? String).flatMap(Kind.init(rawValue:)) else { return nil }
        self.init(id: id, kind: kind, contactID: object["contact_id"] as? String,
                  createdAt: ContactRecord.date(object["created_at"]), expiresAt: ContactRecord.date(object["expires_at"]))
    }
}
