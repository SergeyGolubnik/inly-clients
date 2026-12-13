//
//  BackendSessionClient+Stickers.swift
//  Inly · Services · Stickers
//
//  Что делает: каталог наборов `GET /v1/stickers` и набор целиком `GET /v1/stickers/{pack}/{v}.zip` (C-0072, ADR-079).
//  Зачем: набор, которого нет в приложении, приходит с сервера только целиком — сервер не видит, какой стикер открыт.
//  Связи: StickerStore; callsRequest (BackendSessionClient+Calls); протокол — e2e.md § «Стикеры», openapi `stickers`.
//

import Foundation

/// Набор в каталоге (`StickerPackInfo`).
struct StickerPackInfo: Equatable {
    /// id набора.
    let id: String
    /// Версия.
    let v: Int
    /// Размер zip в байтах.
    let size: Int
}

/// Сервер наборов стикеров.
protocol StickerBackendProviding {
    /// Каталог наборов.
    func stickerCatalog() async throws -> [StickerPackInfo]
    /// Архив набора; 404 — nil.
    func stickerPack(_ pack: String, v: Int) async throws -> Data?
}

/// Наборы стикеров на сервере.
extension BackendSessionClient: StickerBackendProviding {
    func stickerCatalog() async throws -> [StickerPackInfo] {
        let reply = try await callsRequest("GET", "v1/stickers", body: nil)
        guard (200..<300).contains(reply.status) else { throw reply.failure }
        let packs = reply.object["packs"] as? [[String: Any]] ?? []
        return packs.compactMap { pack in
            guard let id = pack["id"] as? String, let v = (pack["v"] as? NSNumber)?.intValue else { return nil }
            return StickerPackInfo(id: id, v: v, size: (pack["size"] as? NSNumber)?.intValue ?? 0)
        }
    }

    func stickerPack(_ pack: String, v: Int) async throws -> Data? {
        let reply = try await callsRequest("GET", "v1/stickers/\(pack)/\(v).zip", body: nil)
        if reply.status == 404 { return nil }
        guard (200..<300).contains(reply.status) else { throw reply.failure }
        return reply.data.isEmpty ? nil : reply.data
    }
}
