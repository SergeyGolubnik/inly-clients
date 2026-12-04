//
// TransferQr.swift
// Inly iOS · Services · Перенос на новый телефон
//
// Что делает: QR переноса `inly://transfer?v=1&k&n&e`: строка и разбор.
// Зачем: новый телефон показывает, старый сканирует (protocol/history-transfer.md § А).
// Связи: TransferService; пара на Kotlin — TransferQr.kt.
//

import Foundation

/// QR переноса.
struct TransferQr: Equatable {
    /// Ключ устройства нового телефона (SPKI base64url).
    let publicKey: String
    /// 16 случайных байт, base64url.
    let nonce: String
    /// Одноразовый ключ шифрования пакета (SPKI base64url).
    let agreementKey: String

    /// Начало строки QR.
    private static let prefix = "inly://transfer?"

    /// Строка для QR.
    var uri: String { "\(Self.prefix)v=1&k=\(publicKey)&n=\(nonce)&e=\(agreementKey)" }

    /// Разбор строки сканера; nil — не QR переноса.
    static func parse(_ text: String) -> TransferQr? {
        let trimmed = text.trimmingCharacters(in: .whitespacesAndNewlines)
        guard trimmed.hasPrefix(prefix) else { return nil }
        var fields: [String: String] = [:]
        for pair in trimmed.dropFirst(prefix.count).split(separator: "&") {
            let parts = pair.split(separator: "=", maxSplits: 1).map(String.init)
            if parts.count == 2, !parts[0].isEmpty { fields[parts[0]] = parts[1] }
        }
        func isKey(_ value: String?) -> Bool {
            guard let value, value.count <= 200, let bytes = decode(value) else { return false }
            return !bytes.isEmpty
        }
        guard fields["v"] == "1", isKey(fields["k"]), isKey(fields["e"]), let nonce = fields["n"], decode(nonce)?.count == 16,
              let key = fields["k"], let agreement = fields["e"] else { return nil }
        return TransferQr(publicKey: key, nonce: nonce, agreementKey: agreement)
    }

    /// base64url-поле; nil — чужие символы.
    private static func decode(_ value: String) -> Data? {
        guard value.allSatisfy({ $0.isLetter && $0.isASCII || $0.isNumber && $0.isASCII || $0 == "-" || $0 == "_" }) else { return nil }
        return Data(base64URL: value)
    }
}
