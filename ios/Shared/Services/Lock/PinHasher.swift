//
//  PinHasher.swift
//  Inly · Блокировка
//
//  Что делает: считает PBKDF2-SHA256 кода-пароля с солью и сравнивает за постоянное время.
//  Зачем: сам код на телефоне не хранится (ADR-066); параметры — как у Android (PinHasher.kt).
//  Связи: AppLock.
//

import CommonCrypto
import Foundation
import Security

/// Хеш кода-пароля.
enum PinHasher {
    /// Итераций для нового кода.
    static let iterations = 120_000
    /// Длина соли, байт.
    private static let saltBytes = 16
    /// Длина хеша, байт.
    private static let keyBytes = 32

    /// Новая случайная соль.
    static func newSalt() -> Data {
        // Буфер соли.
        var bytes = [UInt8](repeating: 0, count: saltBytes)
        _ = SecRandomCopyBytes(kSecRandomDefault, saltBytes, &bytes)
        return Data(bytes)
    }

    /// PBKDF2-SHA256 кода `pin` с солью `salt` за `rounds` итераций.
    static func hash(_ pin: String, salt: Data, rounds: Int) -> Data {
        // Буфер результата.
        var key = [UInt8](repeating: 0, count: keyBytes)
        // Байты кода.
        let password = Array(pin.utf8)
        salt.withUnsafeBytes { saltPtr in
            _ = CCKeyDerivationPBKDF(
                CCPBKDFAlgorithm(kCCPBKDF2), pin, password.count,
                saltPtr.bindMemory(to: UInt8.self).baseAddress, salt.count,
                CCPseudoRandomAlgorithm(kCCPRFHmacAlgSHA256), UInt32(rounds), &key, keyBytes)
        }
        return Data(key)
    }

    /// Совпадает ли код с хешем `expected`; сравнение за постоянное время.
    static func matches(_ pin: String, salt: Data, rounds: Int, expected: Data) -> Bool {
        // Хеш введённого.
        let actual = hash(pin, salt: salt, rounds: rounds)
        guard actual.count == expected.count else { return false }
        return zip(actual, expected).reduce(UInt8(0)) { $0 | ($1.0 ^ $1.1) } == 0
    }
}
