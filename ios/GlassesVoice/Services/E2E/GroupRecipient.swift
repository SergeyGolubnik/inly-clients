//
//  GroupRecipient.swift
//  Inly · Сквозное шифрование
//
//  Что делает: получатель сообщения группы и имя его адреса libsignal на этом устройстве (C-0051, ADR-071).
//  Зачем: контакт шифруется сеансом личного чата, не контакт — отдельным адресом `g:<группа>:<участник>`,
//  по которому движок берёт связки участника группы.
//  Связи: E2eEngine.sealGroup/devicesOf, GroupsService.recipients/senderAddress; аналог на Android — GroupRecipient (E2eEngine.kt).
//

import Foundation

/// Получатель в группе: участник `memberID`; `contactID` — если он мой контакт (тогда общий сеанс с личным чатом).
struct GroupRecipient: Equatable {
    /// Участник.
    let memberID: String
    /// Моя строка контакта, если участник — мой контакт.
    let contactID: String?

    /// Префикс имени адреса участника-не-контакта.
    private static let prefix = "g:"

    /// Имя адреса libsignal на этом устройстве: контакт — `contact_id` (сеанс личного чата), иначе
    /// `g:<группа>:<участник>` (имя локальное; по нему движок берёт связки участника группы).
    func address(_ groupID: String) -> String { contactID ?? "\(Self.prefix)\(groupID):\(memberID)" }

    /// Имя адреса группы → (группа, участник); иное — nil.
    static func parse(_ name: String) -> (groupID: String, memberID: String)? {
        guard name.hasPrefix(prefix) else { return nil }
        let parts = name.dropFirst(prefix.count).split(separator: ":")
        return parts.count == 2 ? (String(parts[0]), String(parts[1])) : nil
    }
}
