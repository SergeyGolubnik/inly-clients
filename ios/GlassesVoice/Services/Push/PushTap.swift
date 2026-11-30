//
//  PushTap.swift
//  Inly · Пуш-уведомления
//
//  Что делает: разбирает касание пуша сервера — идентификатор отправки (счёт открытий), шаг цепочки или рассылку и
//  место, куда вести (`inly: { send, link, campaign }` в теле APNs); звонок (`call_id`) и сообщение (`contact_id`, 2.0-B).
//  Зачем: пуш-уведомления (владелец 26.09, ADR-0018); уведомления действий ассистента (`ActionNotifications`) сюда не
//  попадают — у них нет поля `sova`.
//  Связи: PushService (`handleTap`), ActionNotifications (пересылает касание), PushLink; PushServiceTests.
//

import Foundation

/// Касание пуша сервера.
struct PushTap: Equatable {
    /// Идентификатор отправки (UUID сервера; nil — нет).
    let sendID: String?
    /// Шаг цепочки или рассылка («b:1a2b3c4d»).
    let campaign: String?
    /// Куда вести (nil — просто открыть приложение).
    let link: PushLink?
    /// Входящий звонок обычным пушем (`kind: call`, без CallKit): id звонка; nil — не звонок. Фаза 5.
    var callID: String? = nil
    /// Новое сообщение (`kind: message`, 2.0-B): контакт, чей чат открыть; nil — не сообщение.
    var contactID: String? = nil

    /// Касание из `userInfo` уведомления (nil — не пуш сервера).
    static func parse(_ userInfo: [AnyHashable: Any]) -> PushTap? {
        guard let fields = userInfo["inly"] as? [String: Any] else { return nil }
        // Идентификатор отправки — только UUID (в запрос серверу не уйдёт чужое).
        let send = (fields["send"] as? String).flatMap { UUID(uuidString: $0) == nil ? nil : $0.lowercased() }
        // Звонок: только UUID (как и id отправки).
        let call = fields["kind"] as? String == "call" ? (fields["call_id"] as? String).flatMap { UUID(uuidString: $0) == nil ? nil : $0.lowercased() } : nil
        // Сообщение: контакт — только UUID.
        let contact = fields["kind"] as? String == "message" ? (fields["contact_id"] as? String).flatMap { UUID(uuidString: $0) == nil ? nil : $0.lowercased() } : nil
        return PushTap(sendID: send, campaign: fields["campaign"] as? String, link: (fields["link"] as? String).flatMap(PushLink.init(rawValue:)),
                       callID: call, contactID: contact)
    }
}
