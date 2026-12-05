//
//  GroupInvitePreview.swift
//  Inly · Группы
//
//  Что делает: превью ссылки группы `/g/<код>`: название, число участников, одобрение.
//  Зачем: экран вступления показывает, куда зовут, до вступления.
//  Связи: GroupsService.preview.
//

import Foundation
import Observation

/// Превью ссылки группы.
struct GroupInvitePreview: Equatable {
    /// id группы.
    let groupID: String
    /// Название.
    let title: String
    /// Участников.
    let memberCount: Int
    /// Вступление — с одобрением.
    let joinApproval: Bool
    /// Я уже в группе.
    let member: Bool
}
