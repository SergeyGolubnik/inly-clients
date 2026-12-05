//
//  GroupJoin.swift
//  Inly · Группы
//
//  Что делает: итог вступления по ссылке: вступил или заявка ждёт админа.
//  Зачем: экран вступления знает, открыть чат или ждать.
//  Связи: GroupsService.join.
//

import Foundation
import Observation

/// Итог вступления по ссылке.
enum GroupJoin: Equatable {
    /// Вступил.
    case joined(groupID: String)
    /// Заявка ждёт одобрения админа.
    case pending(groupID: String)
}
