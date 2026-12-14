//
//  GroupInvitePreview.swift
//  Inly · Группы
//
//  Что делает: превью ссылки группы или канала `/g/<код>`: название, число участников, одобрение, вид.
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
    /// Вид: группа или канал (нет поля в ответе старого сервера — группа).
    let kind: GroupKind
    /// Канал: подписчики (`subscriber_count`); nil — сервер ещё не отдаёт поле, общий `member_count` не подставляем.
    let subscriberCount: Int?

    init(groupID: String, title: String, memberCount: Int, joinApproval: Bool, member: Bool, kind: GroupKind = .group,
         subscriberCount: Int? = nil) {
        self.groupID = groupID
        self.title = title
        self.memberCount = memberCount
        self.joinApproval = joinApproval
        self.member = member
        self.kind = kind
        self.subscriberCount = subscriberCount
    }
}
