//
//  ChannelPost.swift
//  Inly · Каналы
//
//  Что делает: пост канала для экранов (расшифрованный) и вложение поста.
//  Зачем: экраны (Ф6) работают с готовой моделью, шифр и сервер скрыты в ChannelService.
//  Связи: ChannelService; как ChannelModels.kt на Android.
//

import Foundation

/// Пост или комментарий канала.
struct ChannelPost: Equatable, Identifiable {
    let id: String
    /// Порядковый номер в канале (порядок показа).
    let num: Int
    /// Номер последнего изменения.
    let seq: Int
    let authorMemberID: String
    /// Пост, к которому комментарий; nil — это пост.
    let parentID: String?
    let ep: Int
    let createdAt: Date
    let editedAt: Date?
    let deleted: Bool
    let pinned: Bool
    let commentCount: Int
    let views: Int
    let reactions: [String: Int]
    let myReaction: String?
    let text: String?
    let attachment: ChannelAttachment?
    let sticker: ChatSticker?
    let linkPreview: LinkPreview?
    /// Имя автора, как он подписался (`n`).
    let authorName: String?
    /// Ответ на `num`.
    let replyTo: Int?
    /// Нет ключа эпохи (или тело не открылось) — «Ждём ключ от автора канала».
    let locked: Bool
    /// Написал я.
    let mine: Bool
}

/// Вложение поста (зашифрованный файл группы; ключ — в Keychain, скачивание — как у группы).
struct ChannelAttachment: Equatable {
    let id: String
    let mime: String
    let name: String?
    let size: Int
}
