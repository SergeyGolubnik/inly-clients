//
// LabelsCipher.swift
// Inly iOS · Services · Устройства
//
// Что делает: шифрует пакет меток контактов для привязанного устройства (C-0040, ADR-055): ECIES P-256 — эфемерный ключ,
// ECDH, HKDF-SHA256 (соль пустая, info `inly-labels-v1`, 32 байта), AES-256-GCM; поля как protocol/ws/device.json LabelsBox.
// Зачем: метки живут только на телефоне; сервер пересылает шифротекст и прочитать его не может.
// Связи: LinkedDevicesService; пара на Kotlin — services/messages/LabelsBox.kt (открывает десктоп).
//

import CryptoKit
import Foundation

/// Шифр пакета меток.
enum LabelsCipher {
    /// Шифротекст `{epk, iv, ct}` (base64url) ключом устройства `recipientSPKI` (SPKI DER base64url); nil — ключ не разобрать.
    static func seal(recipientSPKI: String, plain: Data) -> [String: String]? {
        guard let der = Data(base64URL: recipientSPKI),
              let recipient = try? P256.KeyAgreement.PublicKey(derRepresentation: der) else { return nil }
        let ephemeral = P256.KeyAgreement.PrivateKey()
        guard let shared = try? ephemeral.sharedSecretFromKeyAgreement(with: recipient) else { return nil }
        let key = shared.hkdfDerivedSymmetricKey(using: SHA256.self, salt: Data(), sharedInfo: Data("inly-labels-v1".utf8), outputByteCount: 32)
        guard let box = try? AES.GCM.seal(plain, using: key) else { return nil }
        return ["epk": ephemeral.publicKey.derRepresentation.base64URL,
                "iv": Data(box.nonce).base64URL,
                "ct": (box.ciphertext + box.tag).base64URL]
    }

    /// Новый ключ меток учётной записи (32 байта, base64url) — телефон создаёт один раз (C-0042).
    static func newKey() -> String {
        SymmetricKey(size: .bits256).withUnsafeBytes { Data($0) }.base64URL
    }

    /// Открывает метку с десктопа: AES-256-GCM ключом `key` (base64url), `iv` и `ct` (шифротекст + тег) в base64url; nil — не открылась.
    static func open(key: String, iv: String, ct: String) -> Data? {
        guard let keyData = Data(base64URL: key), let nonceData = Data(base64URL: iv), let body = Data(base64URL: ct), body.count >= 16,
              let nonce = try? AES.GCM.Nonce(data: nonceData),
              let box = try? AES.GCM.SealedBox(nonce: nonce, ciphertext: body.dropLast(16), tag: body.suffix(16)) else { return nil }
        return try? AES.GCM.open(box, using: SymmetricKey(data: keyData))
    }

    /// Открывает шифротекст `{epk, iv, ct}` закрытым ключом `privateKey` (перенос по QR, C-0065); nil — не открылся.
    static func open(privateKey: P256.KeyAgreement.PrivateKey, box: [String: String]) -> Data? {
        guard let epkData = box["epk"].flatMap({ Data(base64URL: $0) }),
              let epk = try? P256.KeyAgreement.PublicKey(derRepresentation: epkData),
              let shared = try? privateKey.sharedSecretFromKeyAgreement(with: epk),
              let nonceData = box["iv"].flatMap({ Data(base64URL: $0) }), let body = box["ct"].flatMap({ Data(base64URL: $0) }),
              body.count >= 16, let nonce = try? AES.GCM.Nonce(data: nonceData),
              let sealed = try? AES.GCM.SealedBox(nonce: nonce, ciphertext: body.dropLast(16), tag: body.suffix(16)) else { return nil }
        let key = shared.hkdfDerivedSymmetricKey(using: SHA256.self, salt: Data(), sharedInfo: Data("inly-labels-v1".utf8), outputByteCount: 32)
        return try? AES.GCM.open(sealed, using: key)
    }

    /// Ключ пакета истории запечатан ключом устройства так же, как метки (protocol/history-package.md).
    static func sealKey(recipientSPKI: String, key: SymmetricKey) -> [String: String]? {
        seal(recipientSPKI: recipientSPKI, plain: Data(key.withUnsafeBytes { Data($0) }.base64URL.utf8))
    }
}

/// base64url для ключей и шифротекстов.
extension Data {
    /// base64url без «=».
    var base64URL: String {
        base64EncodedString().replacingOccurrences(of: "+", with: "-").replacingOccurrences(of: "/", with: "_")
            .replacingOccurrences(of: "=", with: "")
    }

    /// Из base64url.
    init?(base64URL: String) {
        var s = base64URL.replacingOccurrences(of: "-", with: "+").replacingOccurrences(of: "_", with: "/")
        while s.count % 4 != 0 { s += "=" }
        self.init(base64Encoded: s)
    }
}
