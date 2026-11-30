//
//  DeviceKey.swift
//  Inly · Сервер Inly (iPhone)
//
//  Что делает: ключ устройства ECDSA P-256 для входа на сервер (C-0009, ADR-013): открытый ключ (SPKI DER) и подпись
//  строки входа (SHA-256, DER). На телефоне ключ живёт в Secure Enclave: в Keychain лежит только его зашифрованная
//  ссылка, которой можно пользоваться лишь на этом устройстве. Где Secure Enclave нет (симулятор) — программный ключ
//  P-256 в Keychain.
//  Зачем: UUID-как-пароль Совы можно было скопировать; закрытый ключ из Secure Enclave не извлечь.
//  Связи: DeviceIdentity (подпись входа), KeychainStore, StorageKeys.Keychain.deviceKey. Аналог на Android —
//  KeystoreDeviceKey.kt.
//

import CryptoKit
import Foundation

/// Ключ устройства.
struct DeviceKey {
    /// Запись Keychain с ключом (ссылка Secure Enclave или программный ключ).
    let account: String

    /// Открытый ключ: SPKI DER.
    func publicKey() throws -> Data {
        try load().publicKey
    }

    /// Подпись ECDSA P-256 SHA-256 (DER) над `data`.
    func sign(_ data: Data) throws -> Data {
        try load().sign(data)
    }

    /// Ключ из Keychain; нет — создаётся и сохраняется.
    private func load() throws -> (publicKey: Data, sign: (Data) throws -> Data) {
        // Сохранённая запись: «se:» — ссылка Secure Enclave, «sw:» — программный ключ.
        if let stored = KeychainStore.get(account: account), let data = Data(base64Encoded: String(stored.dropFirst(3))) {
            if stored.hasPrefix("se:"), let key = try? SecureEnclave.P256.Signing.PrivateKey(dataRepresentation: data) {
                return (key.publicKey.derRepresentation, { try key.signature(for: $0).derRepresentation })
            }
            if stored.hasPrefix("sw:"), let key = try? P256.Signing.PrivateKey(rawRepresentation: data) {
                return (key.publicKey.derRepresentation, { try key.signature(for: $0).derRepresentation })
            }
        }
        if SecureEnclave.isAvailable {
            // Новый ключ Secure Enclave: доступен после первой разблокировки, только на этом устройстве.
            let key = try SecureEnclave.P256.Signing.PrivateKey()
            KeychainStore.set("se:" + key.dataRepresentation.base64EncodedString(), account: account)
            return (key.publicKey.derRepresentation, { try key.signature(for: $0).derRepresentation })
        }
        // Программный ключ (симулятор).
        let key = P256.Signing.PrivateKey()
        KeychainStore.set("sw:" + key.rawRepresentation.base64EncodedString(), account: account)
        return (key.publicKey.derRepresentation, { try key.signature(for: $0).derRepresentation })
    }
}
