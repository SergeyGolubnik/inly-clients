//
// PhotosPackage.swift
// Inly iOS · Services · Устройства
//
// Что делает: открытый текст снимка фото из телефонной книги (C-0043, ADR-057, protocol/history-package.md § «Снимок фото»):
// кадры `photos` + `photo` (id контакта, байты миниатюры) и отпечаток снимка SHA-256.
// Зачем: на привязанном десктопе — те же фото из книги, что на iPhone; сервер видит только шифротекст.
// Связи: HistoryUploader.sendPhotos (шифр и загрузка), AppContainer.publishPhonePhotos; пара на Kotlin — PhotosPackage.kt.
//

import CryptoKit
import Foundation

/// Снимок фото из книги.
enum PhotosPackage {
    /// Предел одной миниатюры.
    static let photoLimit = 512 * 1024
    /// Предел снимка.
    static let totalLimit = 20 * 1024 * 1024

    /// Что войдёт в снимок: без пустых и больших, по id, до `totalLimit`.
    static func select(_ photos: [String: Data]) -> [(String, Data)] {
        var total = 0
        var result: [(String, Data)] = []
        for id in photos.keys.sorted() {
            guard let data = photos[id], !data.isEmpty, data.count <= photoLimit, total + data.count <= totalLimit else { continue }
            total += data.count
            result.append((id.lowercased(), data))
        }
        return result
    }

    /// Отпечаток: SHA-256 по `id ‖ 0 ‖ байты` (base64url без `=`).
    static func digest(_ photos: [String: Data]) -> String {
        var sha = SHA256()
        for (id, data) in select(photos) {
            sha.update(data: Data(id.utf8) + Data([0]))
            sha.update(data: data)
        }
        return Data(sha.finalize()).base64EncodedString()
            .replacingOccurrences(of: "+", with: "-").replacingOccurrences(of: "/", with: "_").replacingOccurrences(of: "=", with: "")
    }

    /// Пишет снимок в файл кадрами `u32 big-endian длина ‖ заголовок JSON ‖ тело`.
    static func write(_ photos: [String: Data], to url: URL, now: Date = Date()) throws {
        FileManager.default.createFile(atPath: url.path, contents: nil)
        let out = try FileHandle(forWritingTo: url)
        defer { try? out.close() }
        func frame(_ header: [String: Any], _ body: Data = Data()) throws {
            let json = try JSONSerialization.data(withJSONObject: header)
            var length = UInt32(json.count).bigEndian
            try out.write(contentsOf: Data(bytes: &length, count: 4))
            try out.write(contentsOf: json)
            if !body.isEmpty { try out.write(contentsOf: body) }
        }
        try frame(["type": "photos", "version": 1, "created_at": Int(now.timeIntervalSince1970)])
        for (id, data) in select(photos) {
            try frame(["type": "photo", "contact_id": id, "size": data.count], data)
        }
    }
}
