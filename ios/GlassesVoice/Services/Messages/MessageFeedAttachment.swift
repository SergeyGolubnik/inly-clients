//
//  MessageFeedAttachment.swift
//  Inly · Сервисы / Сообщения
//
//  Что делает: вложение в записи ленты сервера (`attachment` в GET /v1/messages): id, вид, тип, имя, размер, длительность,
//  размеры, лежит ли файл на сервере.
//  Зачем: Ф9b — приложение рисует пузырь и решает, скачивать ли файл, до самого скачивания (контракт — backend/API.md).
//  Связи: MessageFeedItem, ChatMessage+Feed, ChatAttachment.
//

import Foundation

/// Вложение записи ленты.
struct MessageFeedAttachment: Equatable {
    /// Id на сервере.
    let id: String
    /// Вид.
    let kind: ChatAttachment.Kind
    /// MIME-тип.
    var mime: String
    /// Имя документа.
    var name: String?
    /// Размер, байт.
    var size: Int
    /// Длительность, мс.
    let durationMs: Int?
    /// Ширина кадра.
    let width: Int?
    /// Высота кадра.
    let height: Int?
    /// Файл ещё на сервере.
    var available: Bool
    /// Видеокружок (`vn` из шифрованного содержимого, C-0054); сервер его не знает.
    var videoNote: Bool?
    /// Эмодзи своего стикера (`sk`, C-0126); сервер его не знает.
    var stickerEmoji: String?

    /// Разбор поля `attachment`; nil — нет вложения или поле не разобрать.
    init?(json: Any?) {
        guard let object = json as? [String: Any], let id = object["id"] as? String,
              let kind = (object["kind"] as? String).flatMap(ChatAttachment.Kind.init(rawValue:)),
              let size = (object["size"] as? NSNumber)?.intValue else { return nil }
        self.id = id.lowercased()
        self.kind = kind
        mime = object["mime"] as? String ?? "application/octet-stream"
        name = object["name"] as? String
        self.size = size
        durationMs = (object["duration_ms"] as? NSNumber)?.intValue
        width = (object["width"] as? NSNumber)?.intValue
        height = (object["height"] as? NSNumber)?.intValue
        available = object["available"] as? Bool ?? false
    }

    /// Вложение на телефоне по записи ленты (файла ещё нет).
    var attachment: ChatAttachment {
        var out = ChatAttachment(kind: kind, mime: mime, name: name, size: size, durationMs: durationMs, width: width, height: height,
                       serverID: id, available: available, videoNote: videoNote)
        if out.canBeSticker, let stickerEmoji, ChatSticker.validEmoji(stickerEmoji) { out.stickerEmoji = stickerEmoji }
        return out
    }
}
