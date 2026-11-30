//
//  PeerPresence.swift
//  Inly · Сервисы / Сообщения
//
//  Что делает: «в сети» собеседника из канала устройства (`hello.presence`, `presence`): сейчас в приложении или когда
//  был; nil у обоих — скрыто (блок или выключенное «был(а) в сети», вопрос 26).
//  Зачем: 2.0-B, Ф9 — шапка чата «в сети» / «был(а) …» как в WhatsApp.
//  Связи: DeviceChannelEvent, MessagesService, ContactChatViewModel.
//

import Foundation

/// Присутствие собеседника.
struct PeerPresence: Equatable {
    /// Сейчас в приложении.
    let online: Bool
    /// Когда был в сети; nil — скрыто или неизвестно.
    let lastSeenAt: Date?

    /// Разбор `{contact_id, online, last_seen_at}`.
    init(json object: [String: Any]) {
        online = object["online"] as? Bool ?? false
        lastSeenAt = MessageFeedItem.date(object["last_seen_at"])
    }

    /// Готовое присутствие (тесты, превью).
    init(online: Bool, lastSeenAt: Date? = nil) {
        self.online = online
        self.lastSeenAt = lastSeenAt
    }
}
