//
//  GroupChat.swift
//  Inly · Группы
//
//  Что делает: ключ чата группы в истории и ленте — `g:<group_id>`.
//  Зачем: история, лента и экраны отличают чат группы от личного по ключу, без второго вида истории.
//  Связи: MessageFeedItem, OutgoingMessage, SealedMessagesBackend; аналог на Android — GroupChat.
//

import Foundation

/// Ключ чата группы в истории и ленте.
enum GroupChat {
    /// Префикс ключа.
    private static let prefix = "g:"

    /// Ключ чата группы.
    static func key(_ groupID: String) -> String { prefix + groupID.lowercased() }

    /// id группы по ключу чата; личный чат — nil.
    static func groupID(_ chatKey: String?) -> String? {
        guard let chatKey, chatKey.hasPrefix(prefix) else { return nil }
        return String(chatKey.dropFirst(prefix.count))
    }

    /// Ключ — чат группы.
    static func isGroup(_ chatKey: String?) -> Bool { groupID(chatKey) != nil }
}
