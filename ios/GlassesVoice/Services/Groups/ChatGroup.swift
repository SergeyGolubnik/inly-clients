//
//  ChatGroup.swift
//  Inly · Группы
//
//  Что делает: группа: название, фото, моя роль и member_id, вступление, «без звука» (C-0051).
//  Зачем: имя ChatGroup — без конфликта с SwiftUI.Group.
//  Связи: GroupEntry, GroupsService; аналог на Android — Group (GroupModels.kt).
//

import Foundation

/// Вид группы по протоколу (C-0073).
enum GroupKind: String, Codable, Equatable {
    case group
    case channel

    init(wire: String?) { self = Self(rawValue: wire ?? "") ?? .group }
}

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
    var kind: GroupKind
    var comments: Bool
    var subscriberCount: Int
    var channelEp: Int
    var channelRekey: Bool

    var isChannel: Bool { kind == .channel }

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
                  inviteURL: o["invite_url"] as? String,
                  kind: GroupKind(wire: o["kind"] as? String), comments: o["comments"] as? Bool ?? false,
                  subscriberCount: (o["subscriber_count"] as? NSNumber)?.intValue ?? 0,
                  channelEp: (o["channel_ep"] as? NSNumber)?.intValue ?? 0, channelRekey: o["channel_rekey"] as? Bool ?? false)
        disappearS = max(0, (o["disappear_s"] as? NSNumber)?.intValue ?? 0)
        disappearBy = (o["disappear_by"] as? String)?.lowercased()
    }

    /// Группа из готовых полей.
    init(id: String, title: String, photoVersion: Int?, myRole: GroupRole, myMemberID: String, joinApproval: Bool,
         muted: Bool, memberCount: Int, createdAt: Date, inviteURL: String? = nil, kind: GroupKind = .group,
         comments: Bool = false, subscriberCount: Int = 0, channelEp: Int = 0, channelRekey: Bool = false) {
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
        self.kind = kind
        self.comments = comments
        self.subscriberCount = subscriberCount
        self.channelEp = channelEp
        self.channelRekey = channelRekey
    }

    /// Снимки старых сборок не содержат полей каналов.
    init(from decoder: Decoder) throws {
        let fields = try decoder.container(keyedBy: CodingKeys.self)
        id = try fields.decode(String.self, forKey: .id)
        title = try fields.decode(String.self, forKey: .title)
        photoVersion = try fields.decodeIfPresent(Int.self, forKey: .photoVersion)
        myRole = try fields.decode(GroupRole.self, forKey: .myRole)
        myMemberID = try fields.decode(String.self, forKey: .myMemberID)
        joinApproval = try fields.decode(Bool.self, forKey: .joinApproval)
        muted = try fields.decode(Bool.self, forKey: .muted)
        memberCount = try fields.decode(Int.self, forKey: .memberCount)
        createdAt = try fields.decode(Date.self, forKey: .createdAt)
        inviteURL = try fields.decodeIfPresent(String.self, forKey: .inviteURL)
        disappearS = try fields.decodeIfPresent(Int.self, forKey: .disappearS)
        disappearBy = try fields.decodeIfPresent(String.self, forKey: .disappearBy)
        kind = GroupKind(wire: try fields.decodeIfPresent(String.self, forKey: .kind))
        comments = try fields.decodeIfPresent(Bool.self, forKey: .comments) ?? false
        subscriberCount = try fields.decodeIfPresent(Int.self, forKey: .subscriberCount) ?? 0
        channelEp = try fields.decodeIfPresent(Int.self, forKey: .channelEp) ?? 0
        channelRekey = try fields.decodeIfPresent(Bool.self, forKey: .channelRekey) ?? false
    }
}
