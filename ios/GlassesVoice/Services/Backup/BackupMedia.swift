//
// BackupMedia.swift
// Inly iOS · Services · Копия переписки
//
// Что делает: вложения копии (protocol/history-transfer.md § Б): файл `inly-media/<имя>`, имя = hex первых 16 байт
// `HMAC(MBK, "media\n<contact>\n<message>")`, ключ = `HMAC(MBK, "media-key\n…")`; содержимое — части как у тела,
// без заголовка, последняя часть с флагом.
// Зачем: тот же файл не грузится повторно, а ключ любого вложения есть в кадре `file_ref` основной копии.
// Связи: BackupService, BackupCrypto; пара на Kotlin — services/backup/BackupMedia.kt.
//

import CryptoKit
import Foundation

/// Вложения копии.
enum BackupMedia {
    /// Папка вложений.
    static let dir = "inly-media"

    /// Имя файла вложения.
    static func name(mbk: Data, contactID: String, messageID: String) -> String {
        hmac(mbk, "media\n\(contactID)\n\(messageID)").prefix(16).map { String(format: "%02x", $0) }.joined()
    }

    /// Ключ файла вложения.
    static func key(mbk: Data, contactID: String, messageID: String) -> Data {
        hmac(mbk, "media-key\n\(contactID)\n\(messageID)")
    }

    /// Зашифровать файл `input` в `output` ключом `key`.
    static func seal(_ input: URL, to output: URL, key: Data) throws {
        let source = try FileHandle(forReadingFrom: input)
        defer { try? source.close() }
        let target = try BackupFile.create(output)
        defer { try? target.close() }
        var index = 0
        var piece = try source.read(upToCount: BackupFile.chunk) ?? Data()
        while true {
            let next = piece.count == BackupFile.chunk ? (try source.read(upToCount: BackupFile.chunk) ?? Data()) : Data()
            let last = next.isEmpty
            guard let sealed = BackupCrypto.sealPart(key: key, index: index, last: last, chunk: piece) else {
                throw CocoaError(.fileWriteUnknown)
            }
            try target.write(contentsOf: sealed)
            if last { break }
            piece = next
            index += 1
        }
    }

    /// Расшифровать `input` в `output`; false — обрезан или не тот ключ.
    static func open(_ input: URL, to output: URL, key: Data) -> Bool {
        guard let source = try? FileHandle(forReadingFrom: input), let target = try? BackupFile.create(output) else { return false }
        defer {
            try? source.close()
            try? target.close()
        }
        let full = BackupFile.chunk + BackupCrypto.ivBytes + BackupCrypto.tagBytes
        var index = 0
        var part = (try? source.read(upToCount: full)) ?? Data()
        guard !part.isEmpty else { return false }
        while true {
            let next = part.count == full ? ((try? source.read(upToCount: full)) ?? Data()) : Data()
            let last = next.isEmpty
            guard let plain = BackupCrypto.openPart(key: key, index: index, last: last, part: part),
                  (try? target.write(contentsOf: plain)) != nil else { return false }
            if last { return true }
            part = next
            index += 1
        }
    }

    /// HMAC-SHA256 текста `text` ключом `key`.
    private static func hmac(_ key: Data, _ text: String) -> Data {
        Data(HMAC<SHA256>.authenticationCode(for: Data(text.utf8), using: SymmetricKey(data: key)))
    }
}
