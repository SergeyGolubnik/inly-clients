//
//  E2eRetryRequest.swift
//  Inly · Сквозное шифрование
//
//  Что делает: запись `GET /v1/messages/retries` — кто не расшифровал моё сообщение и просит переотправить.
//  Зачем: самовосстановление сеанса (C-0064, ADR-068, protocol/e2e.md § «Самовосстановление»).
//  Связи: BackendSessionClient+Messages разбирает, SealedMessagesBackend отвечает через E2eEngine.reseal.
//

import Foundation

/// Просьба переотправить, адресованная этому устройству (C-0064, e2e.md § Самовосстановление).
struct E2eRetryRequest: Equatable, Sendable {
    /// Сообщение.
    let messageID: String
    /// Его client_id.
    let clientID: String
    /// Чат (мой контакт).
    let contactID: String
    /// `peer` — устройство собеседника, `self` — моё другое.
    let to: String
    /// Номер устройства, которое не расшифровало.
    let deviceNo: UInt32

    /// Разбор записи `GET /v1/messages/retries`; nil — неполная.
    init?(json: Any?) {
        guard let o = json as? [String: Any], let id = o["message_id"] as? String, let contact = o["contact_id"] as? String,
              let to = o["to"] as? String, let no = (o["device_no"] as? NSNumber)?.uint32Value else { return nil }
        self.init(messageID: id.lowercased(), clientID: o["client_id"] as? String ?? "", contactID: contact.lowercased(),
                  to: to, deviceNo: no)
    }

    /// Запись по полям.
    init(messageID: String, clientID: String, contactID: String, to: String, deviceNo: UInt32) {
        self.messageID = messageID
        self.clientID = clientID
        self.contactID = contactID
        self.to = to
        self.deviceNo = deviceNo
    }
}
