//
//  E2eSignedKey.swift
//  Inly · Сквозное шифрование · Сервер
//
//  Что делает: хранит подписанный ключ устройства — signed prekey или Kyber prekey: номер, открытый ключ и подпись
//  ключом identity.
//  Зачем: сервер отдаёт их в связке устройства, а движок шлёт в `PUT /v1/keys` (C-0049, protocol/e2e.md);
//  имена полей — как на Android (E2eSignedKey в E2eKeysBackend.kt).
//  Связи: входит в E2eKeysUpload и E2eBundle; разбирает и собирает E2eKeysBackend с HTTPE2eKeysBackend.
//

import Foundation

/// Подписанный ключ (signed prekey или Kyber).
struct E2eSignedKey: Equatable {
    /// Номер ключа (24 бита, по кругу с 1).
    let id: UInt32
    /// Открытый ключ.
    let publicKey: Data
    /// Подпись открытого ключа ключом identity.
    let signature: Data

    /// Тело запроса: значения именами протокола, байты в base64.
    var json: [String: Any] {
        ["id": id, "public_key": publicKey.base64EncodedString(), "signature": signature.base64EncodedString()]
    }

    /// Собирает ключ из готовых частей.
    init(id: UInt32, publicKey: Data, signature: Data) {
        self.id = id
        self.publicKey = publicKey
        self.signature = signature
    }

    /// Разбирает ключ из ответа сервера; nil — поля отсутствуют или не того типа.
    init?(json: Any?) {
        guard let o = json as? [String: Any], let id = (o["id"] as? NSNumber)?.uint32Value,
              let key = (o["public_key"] as? String).flatMap({ Data(base64Encoded: $0) }),
              let sig = (o["signature"] as? String).flatMap({ Data(base64Encoded: $0) }) else { return nil }
        self.init(id: id, publicKey: key, signature: sig)
    }
}
