//
//  E2eEnvelopeOut.swift
//  Inly · Сквозное шифрование
//
//  Что делает: хранит шифрованный конверт для одного устройства — кому и на какое устройство, тип сообщения Signal
//  и тело конверта.
//  Зачем: отправка одним запросом несёт несколько конвертов — собеседнику и моим другим устройствам (C-0049,
//  protocol/e2e.md); JSON собирается руками, как на Android (E2eEnvelopeOut в E2eEngine.kt).
//  Связи: создаёт E2eEngine; передаёт SealedMessagesBackend в исходящее сообщение и правку конвертами.
//

import Foundation

/// Конверт отправки.
struct E2eEnvelopeOut: Equatable {
    /// Адресат: `peer` — собеседник, `self` — моё другое устройство, `member` — участник группы.
    let to: String
    /// Номер устройства адресата.
    let deviceNo: UInt32
    /// Тип сообщения Signal: `prekey` — первый конверт, `whisper` — дальше.
    let type: String
    /// Тело конверта: байты протокола Signal в base64.
    let body: String
    /// Группа (C-0051): участник-адресат при `to: member`; иначе nil.
    var memberID: String?

    /// Тело запроса: те же значения именами протокола.
    var json: [String: Any] {
        var o: [String: Any] = ["to": to, "device_no": deviceNo, "type": type, "body": body]
        if let memberID { o["member_id"] = memberID }
        return o
    }
}
