//
//  E2eBundle.swift
//  Inly · Сквозное шифрование · Сервер
//
//  Что делает: хранит связку PreKeyBundle одного устройства собеседника — номер, registration id, ключ identity,
//  signed prekey, Kyber prekey и одноразовый prekey.
//  Зачем: из связки движок заводит сеанс Signal с устройством (C-0049, protocol/e2e.md); имена полей — как на Android
//  (E2eBundle в E2eKeysBackend.kt).
//  Связи: отдают E2eKeysBackend.contactBundles/selfBundles; превращает в PreKeyBundle E2eEngine.
//

import Foundation

/// Связка PreKeyBundle одного устройства.
struct E2eBundle: Equatable {
    /// Номер устройства на сервере.
    let deviceNo: UInt32
    /// Registration id устройства.
    let registrationID: UInt32
    /// Открытый ключ identity устройства.
    let identityKey: Data
    /// Текущий signed prekey.
    let signedPrekey: E2eSignedKey
    /// Текущий Kyber prekey.
    let kyberPrekey: E2eSignedKey
    /// Одноразовый prekey; nil — запас кончился, останется last-resort Kyber.
    let prekey: E2ePrekey?

    /// Собирает связку из готовых частей.
    init(deviceNo: UInt32, registrationID: UInt32, identityKey: Data, signedPrekey: E2eSignedKey,
         kyberPrekey: E2eSignedKey, prekey: E2ePrekey?) {
        self.deviceNo = deviceNo
        self.registrationID = registrationID
        self.identityKey = identityKey
        self.signedPrekey = signedPrekey
        self.kyberPrekey = kyberPrekey
        self.prekey = prekey
    }

    /// Разбирает связку из ответа сервера; nil — обязательные поля отсутствуют или не того типа.
    init?(json: Any?) {
        guard let o = json as? [String: Any], let no = (o["device_no"] as? NSNumber)?.uint32Value,
              let reg = (o["registration_id"] as? NSNumber)?.uint32Value,
              let identity = (o["identity_key"] as? String).flatMap({ Data(base64Encoded: $0) }),
              let signed = E2eSignedKey(json: o["signed_prekey"]), let kyber = E2eSignedKey(json: o["kyber_prekey"])
        else { return nil }
        self.init(deviceNo: no, registrationID: reg, identityKey: identity, signedPrekey: signed, kyberPrekey: kyber,
                  prekey: E2ePrekey(json: o["prekey"]))
    }
}
