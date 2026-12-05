//
//  AttachmentUpload.swift
//  Inly · Сервисы / Сообщения
//
//  Что делает: запрос на загрузку вложения (`POST /v1/messages/attachments`): контакт, вид, тип, размер, имя документа,
//  длительность и размеры кадра.
//  Зачем: Ф9b — сервер заранее знает размер (квоты, предел 25 МБ) и отдаёт размер части.
//  Связи: BackendSessionClient+Attachments, MessagesService+Attachments, AttachmentSlot.
//

import Foundation

/// Запрос на загрузку вложения.
struct AttachmentUpload: Equatable {
    /// Контакт.
    let contactID: String
    /// Вложение (вид, тип, размер, имя, длительность, размеры).
    let attachment: ChatAttachment
    /// Файл — шифротекст (C-0049): сервер не проверяет сигнатуру.
    var encrypted = false

    /// JSON-тело запроса.
    var body: [String: Any] {
        // Обязательные поля.
        var object: [String: Any] = ["kind": attachment.kind.rawValue, "mime": attachment.mime, "size": attachment.size]
        // Группа (C-0051): ключ чата `g:<id>` уходит как group_id (вложение группы — только шифрованное).
        if let group = GroupChat.groupID(contactID) { object["group_id"] = group } else { object["contact_id"] = contactID }
        if let name = attachment.name { object["name"] = name }
        if let duration = attachment.durationMs { object["duration_ms"] = duration }
        if let width = attachment.width { object["width"] = width }
        if let height = attachment.height { object["height"] = height }
        if encrypted { object["encrypted"] = true }
        return object
    }
}
