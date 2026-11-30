//
//  E2ePrekey.swift
//  Inly · Сквозное шифрование · Сервер
//
//  Что делает: хранит одноразовый EC prekey устройства — номер и открытый ключ.
//  Зачем: сервер отдаёт его в связке устройства один раз, движок пополняет запас через `POST /v1/keys/prekeys`
//  (C-0049, protocol/e2e.md); имена полей — как на Android (E2ePrekey в E2eKeysBackend.kt).
//  Связи: входит в E2eKeysUpload и E2eBundle; разбирает и собирает E2eKeysBackend с HTTPE2eKeysBackend.
//

import Foundation

/// Одноразовый EC prekey.
struct E2ePrekey: Equatable {
    /// Номер ключа (24 бита, по кругу с 1).
    let id: UInt32
    /// Открытый ключ.
    let publicKey: Data

    /// Тело запроса: значения именами протокола, ключ в base64.
    var json: [String: Any] { ["id": id, "public_key": publicKey.base64EncodedString()] }

    /// Собирает ключ из готовых частей.
    init(id: UInt32, publicKey: Data) {
        self.id = id
        self.publicKey = publicKey
    }

    /// Разбирает ключ из ответа сервера; nil — поля отсутствуют или не того типа.
    init?(json: Any?) {
        guard let o = json as? [String: Any], let id = (o["id"] as? NSNumber)?.uint32Value,
              let key = (o["public_key"] as? String).flatMap({ Data(base64Encoded: $0) }) else { return nil }
        self.init(id: id, publicKey: key)
    }
}
