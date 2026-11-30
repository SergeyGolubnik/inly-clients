//
//  ContactRecord.swift
//  Inly · Сервисы / Общение
//
//  Что делает: контакт с сервера (`GET /v1/contacts`, погашение приглашения): id пары, «был(а) в сети», последний
//  звонок, блок, «удалил свои данные». Имени здесь нет — метку контакту задаёт сам пользователь, и она
//  живёт только на устройстве (`ContactsStore`, план «Общение» §3 «Идентичность и контакты»).
//  Зачем: вкладка «Общение» и карточка контакта строятся из value-типа, а не из словаря JSON.
//  Связи: BackendSessionClient+Contacts (разбор), CommunicationService (список), ContactsStore (метки по `id`).
//

import Foundation

/// Контакт Совы (пара устройств, созданная погашением приглашения).
struct ContactRecord: Identifiable, Equatable, Hashable {
    /// Идентификатор контакта (UUID строки `contacts` этого устройства).
    let id: String
    /// Когда собеседник был в сети (округлено сервером до дня); `nil` — неизвестно.
    var peerLastSeenAt: Date?
    /// Последний звонок с этим контактом.
    var lastCallAt: Date?
    /// Контакт заблокирован этим устройством.
    var blocked: Bool
    /// Собеседник удалил свои данные (`/v1/delete`) — звонить нельзя.
    var deleted: Bool
    /// «Без звука» (2.0-B, Ф9c): сообщения от собеседника приходят без пуша.
    var muted: Bool
    /// Версия фото профиля собеседника; nil — фото нет или скрыто (план 2026-10-15-user-avatar).
    var avatarVersion: Int?
    /// Когда контакт появился.
    var createdAt: Date?

    /// Контакт из готовых значений (превью, тесты).
    init(id: String, peerLastSeenAt: Date? = nil, lastCallAt: Date? = nil, blocked: Bool = false, deleted: Bool = false,
         muted: Bool = false, avatarVersion: Int? = nil,
         createdAt: Date? = nil) {
        self.id = id
        self.peerLastSeenAt = peerLastSeenAt
        self.lastCallAt = lastCallAt
        self.blocked = blocked
        self.deleted = deleted
        self.muted = muted
        self.avatarVersion = avatarVersion
        self.createdAt = createdAt
    }

    /// Контакт из JSON сервера (`backend/API.md` «invites.redeem.response»); без `id` — `nil`.
    init?(json value: Any?) {
        guard let object = value as? [String: Any], let id = object["id"] as? String, !id.isEmpty else { return nil }
        self.init(id: id,
                  peerLastSeenAt: ContactRecord.date(object["peer_last_seen_at"]),
                  lastCallAt: ContactRecord.date(object["last_call_at"]),
                  blocked: object["blocked"] as? Bool ?? false,
                  deleted: object["deleted"] as? Bool ?? false,
                  muted: object["muted"] as? Bool ?? false,
                  avatarVersion: (object["avatar_version"] as? NSNumber)?.intValue,
                  createdAt: ContactRecord.date(object["created_at"]))
    }

    /// Секунды Unix из JSON → дата; `null`/нет поля — `nil`.
    static func date(_ value: Any?) -> Date? {
        (value as? NSNumber).map { Date(timeIntervalSince1970: $0.doubleValue) }
    }
}
