//
//  OutgoingMessage.swift
//  Inly · Сервисы / Сообщения
//
//  Что делает: тело `POST /v1/messages` (фикстура `messages.request`): `client_id`, контакт, текст, ответ на,
//  «переслано».
//  Зачем: 2.0-B, Ф9 — повтор отправки тем же `client_id` сервер не дублирует (обрыв сети после отправки).
//  Связи: MessagesService, BackendSessionClient+Messages.
//

import Foundation

/// Исходящее сообщение.
struct OutgoingMessage: Equatable {
    /// Ключ идемпотентности.
    let clientID: String
    /// Контакт.
    let contactID: String
    /// Текст (у вложения — подпись, может быть пустым).
    let text: String
    /// Ответ на (id); nil — не ответ.
    var replyTo: String?
    /// Переслано.
    var forwarded = false
    /// Вложение на сервере (Ф9b); nil — без вложения.
    var attachmentID: String?
    /// Конверты сквозного шифрования (C-0049): тогда текст на сервер не уходит.
    var envelopes: [E2eEnvelopeOut]?

    /// JSON-тело запроса.
    var body: [String: Any] {
        // Обязательные поля.
        var object: [String: Any] = ["client_id": clientID, "forwarded": forwarded]
        // Группа (C-0051): ключ чата `g:<id>` уходит как group_id, contact_id нет.
        if let group = GroupChat.groupID(contactID) { object["group_id"] = group } else { object["contact_id"] = contactID }
        if let envelopes {
            object["envelopes"] = envelopes.map(\.json)
        } else if !text.isEmpty {
            object["text"] = text
        }
        if let attachmentID { object["attachment_id"] = attachmentID }
        if let replyTo { object["reply_to"] = replyTo }
        return object
    }
}
