//
//  GroupRole.swift
//  Inly · Группы
//
//  Что делает: роль участника группы (C-0051, groups.md § Права).
//  Зачем: экраны и правила показывают действия по роли.
//  Связи: ChatGroup, GroupMember; аналог на Android — GroupModels.kt.
//

import Foundation

/// Роль участника.
enum GroupRole: String, Codable, Equatable {
    /// Владелец: роли, передача владения, удаление группы.
    case owner
    /// Админ: состав, название, фото, ссылка, удаление чужих сообщений, жалобы.
    case admin
    /// Участник: пишет и выходит.
    case member
    /// Подписчик канала: читает и выходит.
    case subscriber

    /// Может управлять составом и содержимым.
    var canManage: Bool { self == .owner || self == .admin }

    /// Роль по строке сервера; неизвестная — участник.
    init(wire: String?) { self = GroupRole(rawValue: wire ?? "") ?? .member }
}
