//
//  GroupFailure.swift
//  Inly · Группы
//
//  Что делает: причина отказа маршрутов `/v1/groups*` по коду ответа сервера.
//  Зачем: экраны показывают короткую понятную причину.
//  Связи: GroupsBackend, GroupsService; аналог на Android — GroupFailure.
//

import Foundation

/// Отказ маршрута групп.
enum GroupFailure: Error, Equatable {
    /// Нет связи.
    case network
    /// Группы нет или я не участник.
    case notFound
    /// Не хватает роли.
    case forbidden
    /// Уже 50 участников.
    case full
    /// Владелец выходит только после передачи владения.
    case ownerMustTransfer
    /// Ссылка неверна или отозвана.
    case inviteInvalid
    /// Группы выключены на сервере.
    case unavailable
    /// Для канала нужно обновить клиент.
    case needsUpdate
    /// Нет ключа текущей эпохи канала.
    case noKey
    /// Комментарии канала выключены.
    case commentsOff
    /// Иное.
    case other

    /// Причина по коду ответа сервера.
    init(code: String?) {
        switch code {
        case "group_not_found", "channel_post_not_found": self = .notFound
        case "group_forbidden": self = .forbidden
        case "group_full": self = .full
        case "owner_must_transfer": self = .ownerMustTransfer
        case "group_invite_invalid": self = .inviteInvalid
        case "groups_off", "channels_off": self = .unavailable
        case "channel_needs_update": self = .needsUpdate
        case "channel_epoch_stale": self = .noKey
        case "channel_comments_off": self = .commentsOff
        default: self = .other
        }
    }
}
