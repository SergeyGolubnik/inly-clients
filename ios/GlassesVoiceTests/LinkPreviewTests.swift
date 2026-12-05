//
//  LinkPreviewTests.swift
//  Inly · Тесты превью ссылок
//
//  Что проверяет: первую ссылку и разбор заголовка страницы по общим с Android векторам
//  `protocol/vectors/link-preview/cases.json`, `lp` в содержимом конверта, правила адресов загрузчика и черновики
//  поля ввода (C-0053, ADR-073).
//

import XCTest
@testable import GlassesVoice

final class LinkPreviewTests: XCTestCase {
    func testFirstLinkFollowsVectors() throws {
        for case let item as [String: Any] in try cases()["first_link"] as? [Any] ?? [] {
            let text = item["text"] as? String
            XCTAssertEqual(LinkPreview.firstLink(text), item["link"] as? String, text ?? "")
        }
    }

    func testHtmlFollowsVectors() throws {
        let list = try cases()["html"] as? [[String: Any]] ?? []
        XCTAssertFalse(list.isEmpty)
        for item in list {
            let name = item["name"] as? String ?? ""
            let page = LinkPreviewHtml.parse(item["html"] as? String ?? "", base: item["base"] as? String ?? "")
            let expect = item["expect"] as? [String: Any] ?? [:]
            XCTAssertEqual(page.title, expect["t"] as? String, name)
            XCTAssertEqual(page.description, expect["d"] as? String, name)
            XCTAssertEqual(page.site, expect["s"] as? String, name)
            XCTAssertEqual(page.imageURL, expect["img"] as? String, name)
        }
    }

    func testContentCarriesPreviewAndDropsBrokenOne() throws {
        let preview = LinkPreview(url: "https://example.org/a", title: "Заголовок", site: "Example", image: true)
        let content = E2eContent(text: "смотри https://example.org/a", linkPreview: preview)
        let json = try XCTUnwrap(String(data: JSONEncoder().encode(content), encoding: .utf8))
        XCTAssertTrue(json.contains("\"lp\""))
        XCTAssertTrue(json.contains("\"img\":true"))
        let back = try JSONDecoder().decode(E2eContent.self, from: Data(json.utf8))
        XCTAssertEqual(back.linkPreview, preview)
        // Android пишет то же (u, t, d, s, img); кривое `lp` не роняет сообщение.
        let broken = try JSONDecoder().decode(E2eContent.self, from: Data(#"{"v":1,"text":"x","lp":{"t":1}}"#.utf8))
        XCTAssertEqual(broken.text, "x")
        XCTAssertNil(broken.linkPreview)
        // Получатель: без ссылки в тексте — нет превью, без вложения — нет картинки.
        XCTAssertNil(preview.received(text: "без ссылки", hasAttachment: true))
        XCTAssertEqual(preview.received(text: "https://example.org/a", hasAttachment: false)?.image, false)
    }

    func testLoaderAllowsOnlyPublicHttpsNames() {
        XCTAssertNotNil(HTTPLinkPreviewLoader.allowed("https://example.org/a"))
        XCTAssertNil(HTTPLinkPreviewLoader.allowed("http://example.org/a"))
        XCTAssertNil(HTTPLinkPreviewLoader.allowed("https://127.0.0.1/a"))
        XCTAssertNil(HTTPLinkPreviewLoader.allowed("https://[::1]/a"))
        XCTAssertNil(HTTPLinkPreviewLoader.allowed("https://printer.local/"))
        XCTAssertNil(HTTPLinkPreviewLoader.allowed("https://intranet/"))
        for address in ["10.0.0.1", "192.168.1.1", "172.16.0.1", "127.0.0.1", "169.254.1.1", "100.64.0.1", "::1", "fd00::1", "fe80::1"] {
            XCTAssertTrue(PublicAddress.isPrivate(address), address)
        }
        // 198.18/15 — подмена DNS у VPN на Mac владельца: не частный.
        for address in ["93.184.216.34", "198.18.0.5", "2606:4700::1"] {
            XCTAssertFalse(PublicAddress.isPrivate(address), address)
        }
    }

    @MainActor
    func testDraftsUseSettingCacheAndRemoveDiscardedImage() async {
        let loader = FakeLoader()
        var enabled = true
        var removed: [String] = []
        let drafts = LinkPreviewDrafts(loader: loader, prepare: { _ in
            ChatAttachment(kind: .image, mime: "image/jpeg", size: 3, localFile: "p.jpg")
        }, isEnabled: { enabled }, removeFile: { removed.append($0) })

        let first = await drafts.build("смотри https://example.org/a")
        let again = await drafts.build("смотри https://example.org/a !")
        XCTAssertEqual(first?.preview, LinkPreview(url: "https://example.org/a", title: "Заголовок", image: true))
        XCTAssertEqual(first, again)
        XCTAssertEqual(loader.asked, ["https://example.org/a"])

        drafts.discard(first!)
        XCTAssertEqual(removed, ["p.jpg"])
        enabled = false
        let off = await drafts.build("https://example.org/a")
        XCTAssertNil(off)
    }

    /// Загрузчик-двойник: заголовок и три байта картинки.
    private final class FakeLoader: LinkPreviewLoading, @unchecked Sendable {
        var asked: [String] = []
        func load(_ url: String) async -> LoadedLinkPreview? {
            asked.append(url)
            return LoadedLinkPreview(preview: LinkPreview(url: url, title: "Заголовок"), image: Data([1, 2, 3]))
        }
    }

    /// Векторы: от файла теста вверх до корня репозитория.
    private func cases() throws -> [String: Any] {
        var dir = URL(fileURLWithPath: #filePath).deletingLastPathComponent()
        while dir.path != "/" {
            let file = dir.appendingPathComponent("protocol/vectors/link-preview/cases.json")
            if FileManager.default.fileExists(atPath: file.path) {
                return try JSONSerialization.jsonObject(with: Data(contentsOf: file)) as? [String: Any] ?? [:]
            }
            dir.deleteLastPathComponent()
        }
        XCTFail("не найден protocol/vectors/link-preview/cases.json")
        return [:]
    }
}
