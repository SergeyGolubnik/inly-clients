//
//  ChatGroup.swift
//  Inly · Группы
//
//  Что делает: группа: название, фото, моя роль и member_id, вступление, «без звука» (C-0051).
//  Зачем: имя ChatGroup — без конфликта с SwiftUI.Group.
//  Связи: GroupEntry, GroupsService; аналог на Android — Group (GroupModels.kt).
//

import Foundation

/// Группа.
struct ChatGroup: Codable, Equatable, Identifiable {
    /// id группы.
    let id: String
    /// Название.
    var title: String
    /// Версия фото; nil — фото нет.
    var photoVersion: Int?
    /// Моя роль.
    var myRole: GroupRole
    /// Мой `member_id`.
    let myMemberID: String
    /// Вступление по ссылке — с одобрением.
    var joinApproval: Bool
    /// Мой «без звука».
    var muted: Bool
    /// Участников.
    var memberCount: Int
    /// Создана.
    let createdAt: Date
    /// Активная ссылка группы (только owner/admin); nil — нет.
    var inviteURL: String?
    /// Таймер исчезающих сообщений (`disappear_s`, C-0068), секунды; nil или `0` — выключен (nil — снимок прежней сборки).
    var disappearS: Int?
    /// `member_id` того, кто таймер менял последним (`disappear_by`); nil — никто.
    var disappearBy: String?

    /// Таймер исчезающих, секунды; `0` — выключен.
    var disappearTimer: Int { max(0, disappearS ?? 0) }

    /// Ключ чата группы в истории.
    var chatKey: String { GroupChat.key(id) }

    /// Разбор `Group` сервера; nil — нет id или member_id.
    init?(json: Any?) {
        guard let o = json as? [String: Any], let id = o["id"] as? String, let me = o["my_member_id"] as? String else { return nil }
        self.init(id: id.lowercased(), title: o["title"] as? String ?? "", photoVersion: (o["photo_version"] as? NSNumber)?.intValue,
                  myRole: GroupRole(wire: o["my_role"] as? String), myMemberID: me.lowercased(),
                  joinApproval: o["join_approval"] as? Bool ?? true, muted: o["muted"] as? Bool ?? false,
                  memberCount: (o["member_count"] as? NSNumber)?.intValue ?? 0,
                  createdAt: Date(timeIntervalSince1970: (o["created_at"] as? NSNumber)?.doubleValue ?? 0),
                  inviteURL: o["invite_url"] as? String)
        disappearS = max(0, (o["disappear_s"] as? NSNumber)?.intValue ?? 0)
        disappearBy = (o["disappear_by"] as? String)?.lowercased()
    }

    /// Группа из готовых полей.
    init(id: String, title: String, photoVersion: Int?, myRole: GroupRole, myMemberID: String, joinApproval: Bool,
         muted: Bool, memberCount: Int, createdAt: Date, inviteURL: String? = nil) {
        self.id = id
        self.title = title
        self.photoVersion = photoVersion
        self.myRole = myRole
        self.myMemberID = myMemberID
        self.joinApproval = joinApproval
        self.muted = muted
        self.memberCount = memberCount
        self.createdAt = createdAt
        self.inviteURL = inviteURL
    }
}
