//
//  E2eKeysUpload.swift
//  Inly · Сквозное шифрование · Сервер
//
//  Что делает: хранит тело `PUT /v1/keys` — ключ identity, registration id, signed prekey, last-resort Kyber
//  и порции одноразовых prekey.
//  Зачем: сервер по этому телу собирает связки устройств для собеседников (C-0049, protocol/e2e.md); JSON собирается
//  руками, как на Android (E2eKeysUpload в E2eKeysBackend.kt).
//  Связи: собирает E2eEngine.uploadBody; отправляет E2eKeysBackend.putKeys.
//

import Foundation

/// Тело `PUT /v1/keys`.
struct E2eKeysUpload {
    /// Открытый ключ identity устройства.
    let identityKey: Data
    /// Registration id устройства (1…16380).
    let registrationID: UInt32
    /// Текущий signed prekey.
    let signedPrekey: E2eSignedKey
    /// Kyber prekey последней надежды: сервер его не стирает.
    let kyberLastResort: E2eSignedKey
    /// Порция одноразовых EC prekey.
    let prekeys: [E2ePrekey]
    /// Порция одноразовых Kyber prekey.
    let kyberPrekeys: [E2eSignedKey]

    /// Тело запроса: значения именами протокола, ключи в base64.
    var json: [String: Any] {
        ["identity_key": identityKey.base64EncodedString(), "registration_id": registrationID,
         "signed_prekey": signedPrekey.json, "kyber_last_resort": kyberLastResort.json,
         "prekeys": prekeys.map(\.json), "kyber_prekeys": kyberPrekeys.map(\.json)]
    }
}
