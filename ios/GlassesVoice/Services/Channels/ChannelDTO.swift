//
//  ChannelDTO.swift
//  Inly · Каналы
//
//  Что делает: пост канала с сервера (`ChannelPost`, channels.md), открытый текст поста (до шифра), ключ эпохи в `ks`.
//  Зачем: один формат с сервером и Android (ChannelDto.kt).
//  Связи: HTTPChannelsBackend, ChannelService, ChannelPostStore, SealedMessagesBackend (`ks`).
//

import Foundation

/// Пост или комментарий, как его отдаёт сервер (тело зашифровано).
struct ChannelPostDTO: Codable, Equatable {
    var id: String
    var clientID: String
    var num: Int
    var seq: Int
    var authorMemberID: String
    var parentID: String?
    var ep: Int
    var body: String?
    var attachmentIDs: [String]
    var createdAt: Int
    var editedAt: Int?
    var deletedAt: Int?
    var pinned: Bool
    var commentCount: Int
    var views: Int
    var reactions: [String: Int]
    var myReaction: String?

    enum CodingKeys: String, CodingKey {
        case id, num, seq, ep, body, pinned, views, reactions
        case clientID = "client_id"
        case authorMemberID = "author_member_id"
        case parentID = "parent_id"
        case attachmentIDs = "attachment_ids"
        case createdAt = "created_at"
        case editedAt = "edited_at"
        case deletedAt = "deleted_at"
        case commentCount = "comment_count"
        case myReaction = "my_reaction"
    }

    /// Разбор ответа сервера (`reactions: {counts, mine}`); nil — нет id, client_id или автора.
    init?(json: Any?) {
        guard let o = json as? [String: Any], let id = o["id"] as? String, let client = o["client_id"] as? String,
              let author = o["author_member_id"] as? String else { return nil }
        func int(_ key: String) -> Int? { (o[key] as? NSNumber)?.intValue }
        let reactions = o["reactions"] as? [String: Any]
        self.id = id.lowercased()
        clientID = client
        num = int("num") ?? 0
        seq = int("seq") ?? 0
        authorMemberID = author.lowercased()
        parentID = (o["parent_id"] as? String)?.lowercased()
        ep = int("ep") ?? 0
        body = o["body"] as? String
        attachmentIDs = (o["attachment_ids"] as? [String] ?? []).map { $0.lowercased() }
        createdAt = int("created_at") ?? 0
        editedAt = int("edited_at")
        deletedAt = int("deleted_at")
        pinned = o["pinned"] as? Bool ?? false
        commentCount = int("comment_count") ?? 0
        views = int("views") ?? 0
        self.reactions = (reactions?["counts"] as? [String: NSNumber] ?? [:]).mapValues(\.intValue)
        myReaction = reactions?["mine"] as? String
    }

    /// Пост из готовых полей (тесты).
    init(id: String, clientID: String, num: Int, seq: Int, authorMemberID: String, parentID: String? = nil, ep: Int,
         body: String?, attachmentIDs: [String] = [], createdAt: Int = 0) {
        self.id = id
        self.clientID = clientID
        self.num = num
        self.seq = seq
        self.authorMemberID = authorMemberID
        self.parentID = parentID
        self.ep = ep
        self.body = body
        self.attachmentIDs = attachmentIDs
        self.createdAt = createdAt
        pinned = false
        commentCount = 0
        views = 0
        reactions = [:]
    }
}

/// Ключ одной эпохи: в `ks` сервисного `channel_key` и в кадре `channel_keys` пакета истории.
struct ChannelEpochKey: Codable, Equatable {
    let ep: Int
    let k: String
}

/// Открытый текст поста (как содержимое группы, `e2e.md`): текст, вложение, стикер, превью, имя автора, ответ (`r` — num).
struct ChannelContent: Codable, Equatable {
    var v = 1
    var text: String?
    var attachment: E2eAttachmentKey?
    var sticker: ChatSticker?
    var linkPreview: LinkPreview?
    var name: String?
    var replyTo: Int?

    enum CodingKeys: String, CodingKey {
        case v, text, attachment
        case sticker = "st"
        case linkPreview = "lp"
        case name = "n"
        case replyTo = "r"
    }

    init(text: String? = nil, attachment: E2eAttachmentKey? = nil, sticker: ChatSticker? = nil, linkPreview: LinkPreview? = nil,
         name: String? = nil, replyTo: Int? = nil) {
        self.text = text
        self.attachment = attachment
        self.sticker = sticker
        self.linkPreview = linkPreview
        self.name = name
        self.replyTo = replyTo
    }

    init(from decoder: Decoder) throws {
        let box = try decoder.container(keyedBy: CodingKeys.self)
        v = try box.decodeIfPresent(Int.self, forKey: .v) ?? 1
        text = try? box.decodeIfPresent(String.self, forKey: .text)
        attachment = try? box.decodeIfPresent(E2eAttachmentKey.self, forKey: .attachment)
        sticker = (try? box.decodeIfPresent(ChatSticker.self, forKey: .sticker))?.flatMap(\.normalized)
        linkPreview = try? box.decodeIfPresent(LinkPreview.self, forKey: .linkPreview)
        name = try? box.decodeIfPresent(String.self, forKey: .name)
        replyTo = try? box.decodeIfPresent(Int.self, forKey: .replyTo)
    }
}
