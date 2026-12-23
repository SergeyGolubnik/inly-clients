//
//  GroupMember.swift
//  Inly · Группы
//
//  Что делает: участник группы: member_id, роль, моя строка контакта, номера устройств с ключами.
//  Зачем: адрес шифрования и имя в чате берутся отсюда (ADR-071).
//  Связи: GroupEntry, GroupRecipient; аналог на Android — GroupMember.
//

import Foundation

/// Участник группы.
struct GroupMember: Codable, Equatable, Identifiable {
    /// `member_id` (стабилен и после выхода).
    let memberID: String
    /// Роль.
    var role: GroupRole
    /// Моя строка контакта, если участник — мой контакт.
    var contactID: String?
    /// Это я.
    let me: Bool
    /// Версия фото; nil — нет.
    var avatarVersion: Int?
    /// Номера устройств с ключами.
    var devices: [UInt32]
    /// Когда вступил, секунды Unix; nil — снимок группы сделан прежней сборкой.
    var joinedAt: Int?

    /// Идентификатор для списков.
    var id: String { memberID }

    /// Разбор `GroupMember` сервера.
    init?(json: Any?) {
        guard let o = json as? [String: Any], let id = o["member_id"] as? String else { return nil }
        self.init(memberID: id.lowercased(), role: GroupRole(wire: o["role"] as? String),
                  contactID: (o["contact_id"] as? String)?.lowercased(), me: o["me"] as? Bool ?? false,
                  avatarVersion: (o["avatar_version"] as? NSNumber)?.intValue,
                  devices: (o["devices"] as? [NSNumber] ?? []).map(\.uint32Value),
                  joinedAt: (o["joined_at"] as? NSNumber)?.intValue)
    }

    /// Участник из готовых полей.
    init(memberID: String, role: GroupRole, contactID: String?, me: Bool, avatarVersion: Int?, devices: [UInt32],
         joinedAt: Int? = nil) {
        self.memberID = memberID
        self.role = role
        self.contactID = contactID
        self.me = me
        self.avatarVersion = avatarVersion
        self.devices = devices
        self.joinedAt = joinedAt
    }
}
