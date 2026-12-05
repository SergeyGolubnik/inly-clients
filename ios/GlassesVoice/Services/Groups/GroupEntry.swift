//
//  GroupEntry.swift
//  Inly · Группы
//
//  Что делает: группа вместе с активными участниками — снимок `GET /v1/groups/{id}`.
//  Зачем: каталог групп хранит и отдаёт экранам одну сущность.
//  Связи: GroupsService, GroupsBackend; аналог на Android — GroupEntry.
//

import Foundation

/// Группа с участниками.
struct GroupEntry: Codable, Equatable, Identifiable {
    /// Группа.
    var group: ChatGroup
    /// Активные участники (я — с `me`).
    var members: [GroupMember]

    /// id группы.
    var id: String { group.id }

    /// Участник по `member_id`.
    func member(_ memberID: String?) -> GroupMember? { members.first { $0.memberID == memberID } }
}
