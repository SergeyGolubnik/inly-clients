//
//  E2eEnvelopeIn.swift
//  Inly · Сквозное шифрование
//
//  Что делает: хранит полученный конверт записи ленты — тип сообщения Signal, тело и номер устройства отправителя.
//  Зачем: сервер отдаёт конверт как JSON, разбирать его нужно перед расшифровкой (C-0049, protocol/e2e.md);
//  поля и имена — как на Android (E2eEnvelopeIn в E2eEngine.kt).
//  Связи: разбирает E2eEngine.open из MessageFeedItem.envelope; поля читает SealedMessagesBackend.
//

import Foundation

/// Конверт для этого устройства в записи ленты.
struct E2eEnvelopeIn: Equatable {
    /// Тип сообщения Signal: `prekey` — первый конверт, `whisper` — дальше.
    let type: String
    /// Тело конверта: байты протокола Signal в base64.
    let body: String
    /// Номер устройства, с которого пришёл конверт.
    let senderDeviceNo: UInt32

    /// Собирает конверт из готовых частей.
    init(type: String, body: String, senderDeviceNo: UInt32) {
        self.type = type
        self.body = body
        self.senderDeviceNo = senderDeviceNo
    }

    /// Разбирает конверт из записи ленты; nil — поля отсутствуют или не того типа.
    init?(json: Any?) {
        guard let o = json as? [String: Any], let type = o["type"] as? String, let body = o["body"] as? String,
              let no = (o["sender_device_no"] as? NSNumber)?.uint32Value else { return nil }
        self.init(type: type, body: body, senderDeviceNo: no)
    }
}
