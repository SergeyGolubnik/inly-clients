//
// HistoryDownloader.swift
// Inly iOS · Services · Устройства
//
// Что делает: забирает готовый пакет истории этому устройству (protocol/history-package.md): список
// `GET /v1/devices/history?kind=…`, части `GET …/{id}/parts/{n}` (iv ‖ AES-256-GCM ‖ тег) → открытый текст во временный
// файл, `DELETE …/{id}`. Ключ пакета открывает вызывающий (перенос по QR — одноразовым ключом `e`).
// Зачем: iOS раньше пакеты только отдавал; перенос на iPhone (C-0065) их принимает.
// Связи: TransferService, LabelsCipher, BackendSessionClient; пара на Kotlin — services/devices/HistoryTransfer.kt.
//

import CryptoKit
import Foundation

/// Приём пакета истории.
enum HistoryDownloader {
    /// Готовые пакеты вида `kind`.
    static func pending(kind: String, client: BackendSessionClient) async -> [HistoryReady] {
        guard let reply = try? await client.callsRequest("GET", "v1/devices/history?kind=\(kind)", body: nil),
              (200..<300).contains(reply.status), let list = reply.object["transfers"] as? [[String: Any]] else { return [] }
        return list.compactMap { item in
            guard let id = item["id"] as? String, let parts = (item["parts"] as? NSNumber)?.intValue,
                  let box = item["box"] as? [String: String] else { return nil }
            return HistoryReady(id: id, parts: parts, box: box)
        }
    }

    /// Скачать и расшифровать пакет; `open` открывает ключ пакета (base64url-текст ключа); nil — не удалось.
    static func download(_ ready: HistoryReady, open: ([String: String]) -> Data?, client: BackendSessionClient) async -> URL? {
        guard let keyText = open(ready.box).map({ String(decoding: $0, as: UTF8.self) }), let key = Data(base64URL: keyText) else {
            AppLog.trace(.talk, "история: ключ пакета не открылся")
            return nil
        }
        let plain = FileManager.default.temporaryDirectory.appendingPathComponent("received-\(UUID().uuidString).plain")
        guard let out = try? BackupFile.create(plain) else { return nil }
        defer { try? out.close() }
        for index in 0..<ready.parts {
            var body: Data?
            for _ in 0..<3 where body == nil {
                if let reply = try? await client.bytesRequest("GET", "v1/devices/history/\(ready.id)/parts/\(index)", body: nil),
                   (200..<300).contains(reply.status) { body = reply.data }
            }
            guard let part = body, let opened = openPart(part, key: key), (try? out.write(contentsOf: opened)) != nil else {
                AppLog.trace(.talk, "история: часть \(index) не скачалась или не расшифровалась")
                try? FileManager.default.removeItem(at: plain)
                return nil
            }
        }
        return plain
    }

    /// Стереть пакет на сервере.
    static func delete(_ ready: HistoryReady, client: BackendSessionClient) async {
        _ = try? await client.callsRequest("DELETE", "v1/devices/history/\(ready.id)", body: nil)
    }

    /// Часть: iv(12) ‖ шифротекст ‖ тег(16).
    static func openPart(_ part: Data, key: Data) -> Data? {
        guard part.count >= 28, let nonce = try? AES.GCM.Nonce(data: part.prefix(12)),
              let box = try? AES.GCM.SealedBox(nonce: nonce, ciphertext: part.dropFirst(12).dropLast(16), tag: part.suffix(16)) else { return nil }
        return try? AES.GCM.open(box, using: SymmetricKey(data: key))
    }
}
