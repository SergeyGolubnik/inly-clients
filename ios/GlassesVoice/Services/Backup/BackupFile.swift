//
// BackupFile.swift
// Inly iOS · Services · Копия переписки
//
// Что делает: файл копии `.inlybak` (protocol/history-transfer.md § «Файл копии»): `INLYBAK1` ‖ u32 BE длина заголовка ‖
// заголовок JSON ‖ части. Пишет из открытого текста, читает в открытый текст (обрезка, перестановка — «повреждена»),
// перезаписывает только заголовок (смена фразы).
// Зачем: одинаковый формат с Android; тело большое — работа с файлами частями, не в памяти целиком.
// Связи: BackupCrypto, BackupService; пара на Kotlin — services/backup/BackupFile.kt; тест — BackupFileTests.
//

import Foundation

/// Файл копии.
enum BackupFile {
    /// Кусок открытого текста на часть.
    static let chunk = 524_288
    /// Вид обёртки ключом фразы.
    static let wrapPhrase = "phrase"
    /// Обёртка ключом автоматического возврата (C-0125, ADR-114).
    static let wrapAuto = "auto"
    /// Начало файла.
    private static let magic = Data("INLYBAK1".utf8)
    /// Предел заголовка.
    private static let maxHeader = 64 * 1024

    /// Записать копию в `out` из открытого текста `plain`: новый DK, DK под `mbk`.
    static func write(plain: URL, to out: URL, mbk: Data, deviceID: String, createdAt: Int, wraps: [BackupWrap]) throws {
        let size = (try FileManager.default.attributesOfItem(atPath: plain.path)[.size] as? NSNumber)?.intValue ?? 0
        let parts = max(1, (size + chunk - 1) / chunk)
        let dk = BackupCrypto.newKey()
        guard let dataKey = BackupCrypto.wrapDataKey(mbk: mbk, dk: dk, deviceID: deviceID, createdAt: createdAt) else {
            throw CocoaError(.fileWriteUnknown)
        }
        let header = BackupHeader(createdAt: createdAt, deviceID: deviceID, wraps: wraps, dataKey: dataKey, parts: parts)
        let input = try FileHandle(forReadingFrom: plain)
        defer { try? input.close() }
        let output = try create(out)
        defer { try? output.close() }
        try output.write(contentsOf: try headerBytes(header))
        for index in 0..<parts {
            let piece = try input.read(upToCount: chunk) ?? Data()
            guard let sealed = BackupCrypto.sealPart(key: dk, index: index, last: index == parts - 1, chunk: piece) else {
                throw CocoaError(.fileWriteUnknown)
            }
            try output.write(contentsOf: sealed)
        }
    }

    /// Прочитать копию `input` в открытый текст `plain`; `unwrap` открывает MBK по обёрткам.
    static func read(_ input: URL, to plain: URL, unwrap: ([BackupWrap]) -> Data?) -> BackupReadResult {
        guard let handle = try? FileHandle(forReadingFrom: input) else { return .notBackup }
        defer { try? handle.close() }
        guard let header = readHeader(handle) else { return .notBackup }
        guard let mbk = unwrap(header.wraps) else { return .wrongKey }
        guard let dk = BackupCrypto.unwrapDataKey(mbk: mbk, wrapped: header.dataKey, deviceID: header.deviceID, createdAt: header.createdAt),
              let output = try? create(plain) else { return .corrupt }
        defer { try? output.close() }
        let full = chunk + BackupCrypto.ivBytes + BackupCrypto.tagBytes
        let least = BackupCrypto.ivBytes + BackupCrypto.tagBytes
        for index in 0..<header.parts {
            let last = index == header.parts - 1
            let part = (last ? try? handle.readToEnd() : try? handle.read(upToCount: full)) ?? Data()
            guard (least...full).contains(part.count), last || part.count == full,
                  let opened = BackupCrypto.openPart(key: dk, index: index, last: last, part: part),
                  (try? output.write(contentsOf: opened)) != nil else { return .corrupt }
        }
        return .opened(header, mbk: mbk)
    }

    /// Только заголовок; nil — не копия.
    static func header(_ input: URL) -> BackupHeader? {
        guard let handle = try? FileHandle(forReadingFrom: input) else { return nil }
        defer { try? handle.close() }
        return readHeader(handle)
    }

    /// Копия `input` с новыми обёртками `wraps` в `out`: тело как есть, DK и MBK те же; false — не копия.
    static func rewrap(_ input: URL, to out: URL, wraps: [BackupWrap]) -> Bool {
        guard let handle = try? FileHandle(forReadingFrom: input) else { return false }
        defer { try? handle.close() }
        guard var header = readHeader(handle), let output = try? create(out) else { return false }
        defer { try? output.close() }
        header.wraps = wraps
        guard let bytes = try? headerBytes(header), (try? output.write(contentsOf: bytes)) != nil else { return false }
        while let piece = try? handle.read(upToCount: chunk), !piece.isEmpty {
            guard (try? output.write(contentsOf: piece)) != nil else { return false }
        }
        return true
    }

    /// `INLYBAK1` ‖ u32 BE длина ‖ заголовок JSON.
    private static func headerBytes(_ header: BackupHeader) throws -> Data {
        let json = try JSONEncoder().encode(header)
        var length = UInt32(json.count).bigEndian
        return magic + Data(bytes: &length, count: 4) + json
    }

    /// Заголовок из начала файла; nil — не копия или чужая версия.
    private static func readHeader(_ handle: FileHandle) -> BackupHeader? {
        guard let start = try? handle.read(upToCount: magic.count + 4), start.count == magic.count + 4,
              start.prefix(magic.count) == magic else { return nil }
        let length = Int(start.suffix(4).reduce(UInt32(0)) { $0 << 8 | UInt32($1) })
        guard length > 0, length <= maxHeader, let json = try? handle.read(upToCount: length), json.count == length,
              let header = try? JSONDecoder().decode(BackupHeader.self, from: json),
              header.version == 1, header.parts > 0 else { return nil }
        return header
    }

    /// Новый пустой файл для записи.
    static func create(_ url: URL) throws -> FileHandle {
        try? FileManager.default.removeItem(at: url)
        guard FileManager.default.createFile(atPath: url.path, contents: nil) else { throw CocoaError(.fileWriteUnknown) }
        return try FileHandle(forWritingTo: url)
    }
}
