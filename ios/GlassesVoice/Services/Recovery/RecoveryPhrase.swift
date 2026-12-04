//
//  RecoveryPhrase.swift
//  Inly · Резервная фраза
//
//  Что делает: фраза BIP39 из 12 слов (C-0050, ADR-069, protocol/recovery.md): создание, проверка ввода (слово из
//  словаря, контрольная сумма), подсказки слов и вывод recovery_id / recovery_auth / verifier через HKDF-SHA256.
//  Зачем: фраза и ключи одинаковы на iOS, Android и десктопе — проверяют тестовые векторы recovery.md.
//  Связи: словарь — Bip39Words; ключами пользуется BackendSessionClient+Recovery. Аналог на Android —
//  RecoveryPhrase.kt, PhraseCheck.kt, RecoveryKeys.kt.
//

import CryptoKit
import Foundation

/// Фраза BIP39.
enum RecoveryPhrase {
    /// Слов во фразе.
    static let wordCount = 12
    /// Байт энтропии.
    private static let entropyBytes = 16
    /// Соль HKDF (protocol/recovery.md).
    private static let salt = Data("inly-recovery-v1".utf8)
    /// Слово → номер.
    private static let index: [String: Int] = Dictionary(uniqueKeysWithValues: Bip39Words.all.enumerated().map { ($1, $0) })

    /// Новая фраза из 128 случайных бит.
    static func generate() -> [String] {
        // Случайная энтропия.
        var bytes = [UInt8](repeating: 0, count: entropyBytes)
        _ = SecRandomCopyBytes(kSecRandomDefault, entropyBytes, &bytes)
        return words(Data(bytes))
    }

    /// Проверка ввода: слова в любом регистре, разделитель — любые пробелы.
    static func check(_ input: String) -> PhraseCheck {
        check(input.lowercased().split(whereSeparator: { $0.isWhitespace }).map(String.init))
    }

    /// Проверка списка слов.
    static func check(_ input: [String]) -> PhraseCheck {
        // Слова без пробелов, в нижнем регистре.
        let list = input.map { $0.trimmingCharacters(in: .whitespacesAndNewlines).lowercased() }
        guard list.count == wordCount else { return .wrongCount(list.count) }
        // 132 бита по 11 на слово.
        var bits: [Bool] = []
        for (i, word) in list.enumerated() {
            guard let n = index[word] else { return .unknownWord(i) }
            for shift in stride(from: 10, through: 0, by: -1) { bits.append((n >> shift) & 1 == 1) }
        }
        // Энтропия — первые 128 бит.
        var entropy = Data(count: entropyBytes)
        for i in 0..<128 where bits[i] { entropy[i / 8] |= UInt8(1 << (7 - i % 8)) }
        // Сумма — последние 4 бита.
        let checksum = bits[128...].reduce(0) { $0 << 1 | ($1 ? 1 : 0) }
        return checksum == checksumOf(entropy) ? .valid(entropy) : .badChecksum
    }

    /// Слова словаря, начинающиеся с `prefix` (подсказка при вводе), не больше `limit`.
    static func suggestions(_ prefix: String, limit: Int = 4) -> [String] {
        // Начало слова без пробелов.
        let p = prefix.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
        guard !p.isEmpty else { return [] }
        return Array(Bip39Words.all.lazy.filter { $0.hasPrefix(p) }.prefix(limit))
    }

    /// Есть ли слово в словаре.
    static func isWord(_ word: String) -> Bool {
        index[word.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()] != nil
    }

    /// Ключи для сервера из энтропии (protocol/recovery.md § «Фраза и ключи»).
    static func keys(_ entropy: Data) -> RecoveryKeys {
        // Секрет восстановления.
        let auth = hkdf(entropy, info: "auth", length: 32)
        return RecoveryKeys(recoveryID: base64url(hkdf(entropy, info: "id", length: 16)), recoveryAuth: base64url(auth),
                            verifier: base64url(Data(SHA256.hash(data: auth))))
    }

    /// Слова из энтропии: 128 бит + 4 бита SHA-256 → 12 номеров по 11 бит.
    static func words(_ entropy: Data) -> [String] {
        // Биты энтропии и суммы.
        var bits: [Bool] = entropy.flatMap { byte in (0..<8).map { byte >> (7 - $0) & 1 == 1 } }
        let sum = checksumOf(entropy)
        for shift in stride(from: 3, through: 0, by: -1) { bits.append((sum >> shift) & 1 == 1) }
        return (0..<wordCount).map { w in
            Bip39Words.all[bits[w * 11..<(w + 1) * 11].reduce(0) { $0 << 1 | ($1 ? 1 : 0) }]
        }
    }

    /// Первые 4 бита SHA-256 энтропии.
    private static func checksumOf(_ entropy: Data) -> Int {
        Int(Array(SHA256.hash(data: entropy))[0] >> 4)
    }

    /// HKDF-SHA256 (RFC 5869), соль `inly-recovery-v1`.
    private static func hkdf(_ ikm: Data, info: String, length: Int) -> Data {
        HKDF<SHA256>.deriveKey(inputKeyMaterial: SymmetricKey(data: ikm), salt: salt, info: Data(info.utf8),
                               outputByteCount: length).withUnsafeBytes { Data($0) }
    }

    /// base64url без `=`.
    static func base64url(_ data: Data) -> String {
        DeviceIdentity.base64url(data)
    }
}
