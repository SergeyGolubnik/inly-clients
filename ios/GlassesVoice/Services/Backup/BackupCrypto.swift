//
// BackupCrypto.swift
// Inly iOS · Services · Копия переписки
//
// Что делает: шифр копии переписки (C-0065, ADR-070, protocol/history-transfer.md § Б): ключ фразы
// `K_phrase = HKDF(E, "inly-recovery-v1", "backup")`, обёртка MBK ключом фразы, ключа данных DK ключом MBK, части
// AES-256-GCM с AAD (номер части + признак последней) — от обрезки и перестановки.
// Зачем: Apple и сервер Inly копию не читают; открыть её можно только фразой.
// Связи: BackupFile, BackupMedia, BackupKeyStore; пара на Kotlin — services/backup/BackupCrypto.kt; тест — BackupCryptoTests.
//

import CryptoKit
import Foundation

/// Шифр копии.
enum BackupCrypto {
    /// Длина ключа.
    static let keyBytes = 32
    /// Длина вектора.
    static let ivBytes = 12
    /// Длина тега.
    static let tagBytes = 16
    /// AAD обёртки MBK.
    private static let mbkAAD = Data("inly-backup-v1 mbk".utf8)

    /// Новый случайный ключ (MBK или DK).
    static func newKey() -> Data {
        SymmetricKey(size: .bits256).withUnsafeBytes { Data($0) }
    }

    /// Ключ фразы из энтропии `entropy` (16 байт).
    static func phraseKey(_ entropy: Data) -> Data {
        HKDF<SHA256>.deriveKey(inputKeyMaterial: SymmetricKey(data: entropy), salt: Data("inly-recovery-v1".utf8),
                               info: Data("backup".utf8), outputByteCount: keyBytes).withUnsafeBytes { Data($0) }
    }

    /// MBK под ключом фразы.
    static func wrapMbk(phraseKey: Data, mbk: Data) -> WrappedKey? {
        wrap(key: phraseKey, plain: mbk, aad: mbkAAD)
    }

    /// MBK из обёртки; nil — не та фраза.
    static func unwrapMbk(phraseKey: Data, wrapped: WrappedKey) -> Data? {
        unwrap(key: phraseKey, wrapped: wrapped, aad: mbkAAD)
    }

    /// DK под MBK, привязан к устройству и времени копии.
    static func wrapDataKey(mbk: Data, dk: Data, deviceID: String, createdAt: Int) -> WrappedKey? {
        wrap(key: mbk, plain: dk, aad: dataKeyAAD(deviceID, createdAt))
    }

    /// DK из обёртки; nil — не тот MBK или заголовок подменён.
    static func unwrapDataKey(mbk: Data, wrapped: WrappedKey, deviceID: String, createdAt: Int) -> Data? {
        unwrap(key: mbk, wrapped: wrapped, aad: dataKeyAAD(deviceID, createdAt))
    }

    /// Часть: iv(12) ‖ шифротекст ‖ тег(16), AAD = u32 BE номер ‖ u8 последняя.
    static func sealPart(key: Data, index: Int, last: Bool, chunk: Data) -> Data? {
        guard let box = try? AES.GCM.seal(chunk, using: SymmetricKey(data: key), authenticating: partAAD(index, last)) else { return nil }
        return Data(box.nonce) + box.ciphertext + box.tag
    }

    /// Открытая часть; nil — подменена, не на своём месте или не тот ключ.
    static func openPart(key: Data, index: Int, last: Bool, part: Data) -> Data? {
        guard part.count >= ivBytes + tagBytes, let nonce = try? AES.GCM.Nonce(data: part.prefix(ivBytes)),
              let box = try? AES.GCM.SealedBox(nonce: nonce, ciphertext: part.dropFirst(ivBytes).dropLast(tagBytes),
                                               tag: part.suffix(tagBytes)) else { return nil }
        return try? AES.GCM.open(box, using: SymmetricKey(data: key), authenticating: partAAD(index, last))
    }

    /// Обёртка: AES-256-GCM ключом `key` с AAD `aad`.
    private static func wrap(key: Data, plain: Data, aad: Data) -> WrappedKey? {
        guard let box = try? AES.GCM.seal(plain, using: SymmetricKey(data: key), authenticating: aad) else { return nil }
        return WrappedKey(iv: Data(box.nonce).base64URL, ct: (box.ciphertext + box.tag).base64URL)
    }

    /// Снять обёртку; nil — не тот ключ или подмена.
    private static func unwrap(key: Data, wrapped: WrappedKey, aad: Data) -> Data? {
        guard let iv = Data(base64URL: wrapped.iv), let body = Data(base64URL: wrapped.ct), body.count >= tagBytes,
              let nonce = try? AES.GCM.Nonce(data: iv),
              let box = try? AES.GCM.SealedBox(nonce: nonce, ciphertext: body.dropLast(tagBytes), tag: body.suffix(tagBytes))
        else { return nil }
        return try? AES.GCM.open(box, using: SymmetricKey(data: key), authenticating: aad)
    }

    /// AAD обёртки DK: привязка к устройству и времени копии.
    private static func dataKeyAAD(_ deviceID: String, _ createdAt: Int) -> Data {
        Data("inly-backup-v1 dk\n\(deviceID)\n\(createdAt)".utf8)
    }

    /// AAD части: u32 BE номер ‖ u8 последняя.
    private static func partAAD(_ index: Int, _ last: Bool) -> Data {
        var number = UInt32(index).bigEndian
        return Data(bytes: &number, count: 4) + Data([last ? 1 : 0])
    }
}
