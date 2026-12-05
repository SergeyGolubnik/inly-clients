//
//  GroupJoinRequest.swift
//  Inly · Группы
//
//  Что делает: заявка на вступление для админа.
//  Зачем: одобрение заявок по ссылке с `join_approval` (ADR-071 п.5).
//  Связи: GroupsService.requests/decide.
//

import Foundation
import Observation

/// Заявка на вступление.
struct GroupJoinRequest: Equatable, Identifiable {
    /// id заявки.
    let id: String
    /// Моя строка контакта, если он мой контакт.
    let contactID: String?
    /// Когда подана.
    let createdAt: Date
}
