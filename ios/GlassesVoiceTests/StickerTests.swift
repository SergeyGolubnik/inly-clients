//
//  StickerTests.swift
//  Inly · Тесты
//
//  Что проверяет: стикер в содержимом (`st`), слияние с лентой, разбор zip без сжатия, хранилище наборов — вшитый
//  набор, загрузка целиком, отказ на кривой архив, пауза после неудачи, недавние (C-0072, ADR-079).
//

import XCTest
@testable import GlassesVoice

final class StickerTests: XCTestCase {
    private let webp = Data([1, 2, 3])

    private func manifest(_ id: String, _ v: Int, _ ids: [String]) -> Data {
        let items = ids.map { "{\"i\":\"\($0)\",\"e\":\"🐱\"}" }.joined(separator: ",")
        return Data("{\"id\":\"\(id)\",\"v\":\(v),\"title\":{\"ru\":\"Котики\"},\"cover\":\"\(ids[0])\",\"stickers\":[\(items)]}".utf8)
    }

    /// Zip без сжатия: только локальные заголовки (центральный каталог разбору не нужен).
    private func storedZip(_ files: [(String, Data)], method: UInt16 = 0) -> Data {
        var out = Data()
        func le16(_ v: Int) { out.append(contentsOf: [UInt8(v & 0xFF), UInt8(v >> 8 & 0xFF)]) }
        func le32(_ v: Int) { le16(v & 0xFFFF); le16(v >> 16 & 0xFFFF) }
        for (name, data) in files {
            le32(0x0403_4B50); le16(10); le16(0); le16(Int(method)); le16(0); le16(0); le32(0)
            le32(data.count); le32(data.count); le16(name.utf8.count); le16(0)
            out.append(Data(name.utf8)); out.append(data)
        }
        return out
    }

    /// Сервер с набором `cats` v2.
    private final class Server: StickerBackendProviding {
        var zip: Data?
        var catalogCalls = 0
        init(_ zip: Data?) { self.zip = zip }
        func stickerCatalog() async throws -> [StickerPackInfo] {
            catalogCalls += 1
            return [StickerPackInfo(id: "cats", v: 2, size: 100)]
        }
        func stickerPack(_ pack: String, v: Int) async throws -> Data? { zip }
    }

    private func tempDir() -> URL {
        let url = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString)
        try? FileManager.default.createDirectory(at: url, withIntermediateDirectories: true)
        return url
    }

    private func baseDir() throws -> URL {
        let url = tempDir()
        try manifest("inly", 1, ["hello", "love"]).write(to: url.appendingPathComponent("manifest.json"))
        try webp.write(to: url.appendingPathComponent("hello.webp"))
        return url
    }

    func testContentCarriesSticker() throws {
        let sticker = ChatSticker(pack: "inly", id: "hello", emoji: "👋")
        let data = try JSONEncoder().encode(E2eContent(text: "👋", sticker: sticker))
        let object = try XCTUnwrap(JSONSerialization.jsonObject(with: data) as? [String: Any])
        XCTAssertEqual(object["st"] as? [String: String], ["p": "inly", "i": "hello", "e": "👋"])
        XCTAssertEqual(try JSONDecoder().decode(E2eContent.self, from: data).sticker, sticker)
        // Кривой стикер — сообщение остаётся эмодзи-текстом.
        let bad = Data("{\"v\":1,\"text\":\"👋\",\"st\":{\"p\":\"Bad Pack\",\"i\":\"hello\",\"e\":\"👋\"}}".utf8)
        let content = try JSONDecoder().decode(E2eContent.self, from: bad)
        XCTAssertNil(content.sticker)
        XCTAssertEqual(content.text, "👋")
    }

    func testDeletedMessageLosesSticker() throws {
        var item = try XCTUnwrap(MessageFeedItem(json: ["id": "m1", "seq": 1, "direction": "in", "created_at": 1, "text": "👋"]))
        item.sticker = ChatSticker(pack: "inly", id: "hello", emoji: "👋")
        var message = ChatMessage(item: item, contactID: "c1")
        XCTAssertEqual(message.displaySticker?.id, "hello")
        let deleted = try XCTUnwrap(MessageFeedItem(json: ["id": "m1", "seq": 2, "direction": "in", "created_at": 1, "deleted": true]))
        message.apply(deleted)
        XCTAssertNil(message.sticker)
    }

    func testStoredZipEntries() {
        let zip = storedZip([("manifest.json", Data("{}".utf8)), ("a.webp", webp), ("../evil.webp", webp), ("x.txt", webp)])
        let files = StickerStore.storedZipEntries(zip)
        XCTAssertEqual(Set(files?.keys ?? [:].keys), ["manifest.json", "a.webp"])
        XCTAssertEqual(files?["a.webp"], webp)
        XCTAssertNil(StickerStore.storedZipEntries(storedZip([("a.webp", webp)], method: 8)))
        XCTAssertNil(StickerStore.storedZipEntries(Data([1, 2, 3])))
    }

    @MainActor
    func testBasePackAndImage() async throws {
        let store = StickerStore(baseDir: try baseDir(), dir: tempDir(), backend: { nil })
        XCTAssertEqual(store.packs.map(\.id), ["inly"])
        XCTAssertEqual(store.packs.first?.title("ru"), "Котики")
        XCTAssertEqual(store.image(ChatSticker(pack: "inly", id: "hello", emoji: "👋")), webp)
        XCTAssertNil(store.image(ChatSticker(pack: "inly", id: "love", emoji: "❤️")))
        XCTAssertNil(store.image(ChatSticker(pack: "cats", id: "a", emoji: "🐱")))
        let ensured = await store.ensure("inly")
        XCTAssertTrue(ensured)
    }

    @MainActor
    func testDownloadedPackSurvivesRestart() async throws {
        let dir = tempDir()
        let zip = storedZip([("manifest.json", manifest("cats", 2, ["a", "b"])), ("a.webp", webp), ("b.webp", webp)])
        let store = StickerStore(baseDir: try baseDir(), dir: dir, backend: { Server(zip) })
        let ok = await store.ensure("cats")
        XCTAssertTrue(ok)
        XCTAssertEqual(store.image(ChatSticker(pack: "cats", id: "b", emoji: "🐱")), webp)
        let again = StickerStore(baseDir: try baseDir(), dir: dir, backend: { nil })
        XCTAssertEqual(again.packs.map(\.id), ["inly", "cats"])
    }

    @MainActor
    func testBadArchiveAndRetryPause() async throws {
        var clock = Date(timeIntervalSince1970: 0)
        let server = Server(storedZip([("manifest.json", manifest("cats", 2, ["a", "b"])), ("a.webp", webp)]))
        let store = StickerStore(baseDir: try baseDir(), dir: tempDir(), backend: { server }, now: { clock })
        var ok = await store.ensure("cats")
        XCTAssertFalse(ok)
        ok = await store.ensure("cats")
        XCTAssertFalse(ok)
        XCTAssertEqual(server.catalogCalls, 1)
        clock = clock.addingTimeInterval(61)
        server.zip = storedZip([("manifest.json", manifest("dogs", 2, ["a"])), ("a.webp", webp)])
        ok = await store.ensure("cats")
        XCTAssertFalse(ok)
        XCTAssertEqual(server.catalogCalls, 2)
        XCTAssertEqual(store.packs.map(\.id), ["inly"])
    }

    @MainActor
    func testRecentNewestFirstOnDisk() throws {
        let dir = tempDir()
        let store = StickerStore(baseDir: try baseDir(), dir: dir, backend: { nil })
        let hello = ChatSticker(pack: "inly", id: "hello", emoji: "👋")
        let love = ChatSticker(pack: "inly", id: "love", emoji: "❤️")
        store.used(hello); store.used(love); store.used(hello)
        XCTAssertEqual(store.recent, [hello, love])
        XCTAssertEqual(StickerStore(baseDir: try baseDir(), dir: dir, backend: { nil }).recent, [hello, love])
    }
}
