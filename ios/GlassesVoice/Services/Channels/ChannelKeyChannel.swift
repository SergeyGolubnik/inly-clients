//
//  ChannelKeyChannel.swift
//  Inly · Каналы
//
//  Что делает: мост ключей эпох `svc: "channel_key"` между шифрованием сообщений и каналами: принятые (уже сверенные:
//  отправитель — автор канала) — в ChannelKeyStore, исходящие — SealedMessagesBackend шлёт тихим адресным пачками.
//  Зачем: ключи идут по сеансам libsignal (`/v1/messages` silent + only), но мимо ленты и истории.
//  Связи: SealedMessagesBackend (`channelKeys`), ChannelService; как ChannelKeyChannel.kt на Android.
//

import Foundation

/// Ключи эпох каналов: хранилище и отправка.
@MainActor
final class ChannelKeyChannel {
    let store: ChannelKeyStore
    /// Отправка: канал, ключи, кому (member_id; свой — моим устройствам); true — ушло.
    var sender: ((String, [Int: Data], [String]) async -> Bool)?

    init(store: ChannelKeyStore) { self.store = store }

    /// Ключи от автора канала; true — появилось новое.
    @discardableResult
    func receive(_ groupID: String, _ keys: [Int: Data]) -> Bool { store.put(groupID, keys) }

    /// Все ключи канала участникам; false — не ушло.
    func send(_ groupID: String, _ keys: [Int: Data], to members: [String]) async -> Bool {
        guard !members.isEmpty, !keys.isEmpty else { return true }
        guard let sender else { return false }
        return await sender(groupID, keys, members)
    }
}
