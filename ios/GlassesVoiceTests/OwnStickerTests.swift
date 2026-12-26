//
//  OwnStickerTests.swift
//  Inly · Тесты своих стикеров и режима чтения
//
//  Что проверяет: `sk` в содержимом, «Мои стикеры» на диске, вложение стикера, пакет истории, отправка из чата, кадр
//  (C-0126, ADR-115); размер текста режима чтения (ADR-116).
//  Связи: StickerStore, StickerPicture, StickerCrop, E2eContent, HistoryUploader/Reader, AppearanceApplier.
//

import XCTest
@testable import GlassesVoice

@MainActor
final class OwnStickerTests: XCTestCase {
    /// Папка наборов.
    private var dir: URL!

    override func setUp() async throws {
        dir = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString)
        try FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true)
    }

    override func tearDown() async throws {
        try? FileManager.default.removeItem(at: dir)
    }

    /// Хранилище без базового набора и сервера.
    private func store() -> StickerStore { StickerStore(baseDir: dir.appendingPathComponent("base"), dir: dir, backend: { nil }) }

    /// PNG стикера из фото цвета `color`.
    private func picture(_ color: UIColor, _ shape: StickerCrop.Shape = .square) throws -> Data {
        let photo = UIGraphicsImageRenderer(size: CGSize(width: 300, height: 200)).image { context in
            color.setFill()
            context.fill(CGRect(x: 0, y: 0, width: 300, height: 200))
        }
        return try XCTUnwrap(StickerCrop().png(photo, shape))
    }

    func testContentCarriesOwnSticker() throws {
        let json = String(decoding: try JSONEncoder().encode(E2eContent(stickerEmoji: "😎")), as: UTF8.self)
        XCTAssertTrue(json.contains("\"sk\":\"😎\""))
        XCTAssertEqual(try JSONDecoder().decode(E2eContent.self, from: Data(json.utf8)).stickerEmoji, "😎")
        XCTAssertNil(try JSONDecoder().decode(E2eContent.self, from: Data(#"{"v":1,"sk":5}"#.utf8)).stickerEmoji)
    }

    func testOnlySmallTransparentImageIsSticker() {
        XCTAssertTrue(ChatAttachment(kind: .image, mime: "image/webp", size: 1).canBeSticker)
        XCTAssertFalse(ChatAttachment(kind: .image, mime: "image/jpeg", size: 1).canBeSticker)
        XCTAssertFalse(ChatAttachment(kind: .file, mime: "image/png", size: 1).canBeSticker)
        XCTAssertFalse(ChatAttachment(kind: .image, mime: "image/png", size: 1024 * 1024 + 1).canBeSticker)
        XCTAssertFalse(ChatSticker.validEmoji("  "))
        XCTAssertFalse(ChatSticker.validEmoji(String(repeating: "a", count: 17)))
    }

    func testCropMakesTransparentPicture() throws {
        let info = try XCTUnwrap(StickerPicture(picture(.red, .circle)))
        XCTAssertEqual([info.width, info.height], [512, 512])
        XCTAssertEqual(info.mime, "image/png")
        XCTAssertNil(StickerPicture(Data("не картинка".utf8)))
        // Сдвиг упирается в край фото, масштаб — в пределы.
        let size = CGSize(width: 1200, height: 600)
        let far = StickerCrop().moved(dx: 9, dy: 9, size: size, shape: .square)
        XCTAssertEqual(far.x, 0.5, accuracy: 0.001)
        XCTAssertEqual(far.y, 0, accuracy: 0.001)
        XCTAssertEqual(far.moved(zoomBy: 100, size: size, shape: .square).zoom, StickerCrop.maxZoom)
    }

    func testOwnListLivesOnDisk() throws {
        let first = store()
        let red = try XCTUnwrap(first.addOwn(picture(.red), emoji: "😎"))
        let blue = try XCTUnwrap(first.addOwn(picture(.blue), emoji: "👍"))
        XCTAssertNil(first.addOwn(Data([1, 2, 3]), emoji: "👍"))
        XCTAssertNil(first.addOwn(try picture(.green), emoji: " "))
        // Та же картинка поднимается наверх, а не повторяется.
        XCTAssertEqual(first.addOwn(try picture(.red), emoji: "😎"), red)
        XCTAssertEqual(first.own, [red, blue])
        first.used(red)
        let again = store()
        XCTAssertEqual(again.own, [red, blue])
        XCTAssertNotNil(again.image(red))
        again.removeOwn(red.id)
        XCTAssertEqual(again.own, [blue])
        XCTAssertTrue(again.recent.isEmpty)
        XCTAssertNil(again.image(red))
        XCTAssertEqual(store().own, [blue])
    }

    func testOwnStickerGoesAsAttachment() async throws {
        let backend = FakeCommunicationBackend()
        backend.contactsList = [ContactRecord(id: "c1")]
        let service = CommunicationService(backend: backend,
                                           store: ContactsStore(defaults: UserDefaults(suiteName: UUID().uuidString)!))
        let files = AttachmentFiles(directory: dir.appendingPathComponent("att"))
        let messages = MessagesService(backend: FakeMessagesBackend(), store: MessagesStore(fileURL: nil, files: files))
        let model = ContactChatViewModel(contactID: "c1", service: service, messages: messages)
        let stickers = store()
        model.stickers = stickers
        await model.onAppear()
        let own = try XCTUnwrap(stickers.addOwn(picture(.red), emoji: "😎"))
        await model.sendSticker(own)
        let sent = try XCTUnwrap(messages.store.messages(for: "c1").last)
        XCTAssertNil(sent.sticker)
        XCTAssertEqual(sent.attachment?.stickerEmoji, "😎")
        XCTAssertEqual(sent.attachment?.mime, "image/png")
    }

    func testHistoryPackageKeepsOwnSticker() throws {
        let picture = ChatAttachment(kind: .image, mime: "image/webp", size: 9, width: 512, height: 512, stickerEmoji: "😎")
        let message = ChatMessage(id: "m1", clientID: nil, contactID: "c1", outgoing: true, text: nil, replyTo: nil, forwarded: false,
                                  createdAt: Date(timeIntervalSince1970: 1), editedAt: nil, deleted: false, deliveredAt: nil,
                                  readAt: nil, reactionMine: nil, reactionPeer: nil, delivery: .sent, failureCode: nil, seq: nil,
                                  attachment: picture)
        let object = HistoryUploader.json(message)
        XCTAssertEqual((object["attachment"] as? [String: Any])?["sticker_emoji"] as? String, "😎")
        XCTAssertEqual(HistoryReader.message(object, contactID: "c1")?.attachment?.stickerEmoji, "😎")
    }

    func testReadingSizeGrowsOverSystem() {
        typealias Reading = AppearanceApplier.Reading
        XCTAssertEqual(Reading.category(.large, steps: 0), .large)
        XCTAssertEqual(Reading.category(.large, steps: 3), .extraExtraExtraLarge)
        XCTAssertEqual(Reading.category(.accessibilityMedium, steps: 4), .accessibilityExtraLarge)
        // Системный размер крупнее предела не уменьшается.
        XCTAssertEqual(Reading.category(.accessibilityExtraExtraExtraLarge, steps: 4), .accessibilityExtraExtraExtraLarge)
    }
}
