//
//  MessageAttachmentsTests.swift
//  Inly · Тесты сообщений
//
//  Что делает: вложения сообщений (Ф9b) — загрузка своего файла частями и отправка сообщения со ссылкой, повтор после
//  сбоя, скачивание чужого с подтверждением «сохранил», автозагрузка по правилу, «удалено у всех» стирает файл,
//  разбор поля `attachment` ленты.
//  Зачем: файл лежит только на телефонах собеседников, на сервере — до доставки (вопрос 20).
//  Связи: MessagesService+Attachments, MessagesService+Actions, MessagesStore, AttachmentFiles, FakeMessagesBackend.
//

import XCTest
@testable import GlassesVoice

/// Тесты вложений.
@MainActor
final class MessageAttachmentsTests: XCTestCase {
    /// Контакт переписки.
    private let contact = "5f0c1d2e-3a4b-4c5d-8e6f-7a8b9c0d1e2f"
    /// Сервер.
    private var backend: FakeMessagesBackend!
    /// Папка файлов теста.
    private var files: AttachmentFiles!
    /// Сервис.
    private var service: MessagesService!

    /// Сервис над временной папкой файлов.
    override func setUp() async throws {
        backend = FakeMessagesBackend()
        files = AttachmentFiles(directory: FileManager.default.temporaryDirectory.appendingPathComponent("att-\(UUID().uuidString)"))
        service = MessagesService(backend: backend, store: MessagesStore(fileURL: nil, files: files))
    }

    /// Папка теста удаляется.
    override func tearDown() async throws {
        files.removeAll()
    }

    /// Вложение с файлом в папке.
    private func photo(bytes: Int = 10) throws -> ChatAttachment {
        let name = try files.write(Data(repeating: 7, count: bytes), extension: "jpg")
        return ChatAttachment(kind: .image, mime: "image/jpeg", size: bytes, width: 4, height: 3, localFile: name)
    }

    /// Своё: части по 4 байта (3 части), затем сообщение со ссылкой на вложение; подпись — текст сообщения.
    func testSendUploadsPartsThenMessage() async throws {
        let failure = await service.send(attachment: try photo(), caption: " Смотри ", to: contact)
        XCTAssertNil(failure)
        XCTAssertEqual(backend.parts["att-1"]?.map(\.count), [4, 4, 2])
        XCTAssertEqual(backend.sent.last?.attachmentID, "att-1")
        XCTAssertEqual(backend.sent.last?.text, "Смотри")
        let message = try XCTUnwrap(service.store.messages(for: contact).last)
        XCTAssertEqual(message.delivery, .sent)
        XCTAssertEqual(message.attachment?.serverID, "att-1")
        XCTAssertEqual(message.attachment?.transfer, .idle)
        XCTAssertEqual(message.attachment?.progress, 1)
    }

    /// Сбой загрузки — «не отправлено»; повтор грузит файл заново и отправляет; без подписи — тело без текста.
    func testUploadFailureAndRetry() async throws {
        backend.attachmentFailure = .network("offline")
        let failure = await service.send(attachment: try photo(), caption: "", to: contact)
        XCTAssertEqual(failure, .network("offline"))
        let failed = try XCTUnwrap(service.store.messages(for: contact).last)
        XCTAssertEqual(failed.delivery, .failed)
        XCTAssertNil(failed.text)
        backend.attachmentFailure = nil
        let retried = await service.retry(messageID: failed.id, contactID: contact)
        XCTAssertNil(retried)
        XCTAssertEqual(backend.sent.last?.body["text"] as? String, nil, "an attachment without a caption sends no text")
        XCTAssertEqual(backend.sent.last?.body["attachment_id"] as? String, "att-1")
    }

    /// Чужое: лента → пузырь без файла; скачивание кладёт файл и подтверждает; «удалено у всех» стирает файл.
    func testDownloadConfirmAndDeleteForEveryone() async throws {
        service.shouldAutoDownload = { _ in false }
        let item = try XCTUnwrap(MessageFeedItem(json: ["id": "m1", "seq": 1, "contact_id": contact, "direction": "in", "text": NSNull(),
                                                         "created_at": 1_760_500_000,
                                                         "attachment": ["id": "srv-1", "kind": "image", "mime": "image/jpeg", "size": 3,
                                                                        "width": 4, "height": 3, "available": true]]))
        backend.pages = [MessageFeedPage(items: [item], next: 1, more: false)]
        backend.files["srv-1"] = Data([1, 2, 3])
        await service.sync()
        var message = try XCTUnwrap(service.store.message(id: "m1", contactID: contact))
        XCTAssertEqual(message.attachment?.isLocal, false)
        XCTAssertTrue(backend.confirmed.isEmpty, "no auto-download by the rule")
        await service.download(messageID: "m1", contactID: contact)
        message = try XCTUnwrap(service.store.message(id: "m1", contactID: contact))
        let name = try XCTUnwrap(message.attachment?.localFile)
        XCTAssertEqual(try Data(contentsOf: files.url(for: name)), Data([1, 2, 3]))
        XCTAssertEqual(backend.confirmed, ["srv-1"])
        XCTAssertEqual(message.attachment?.available, false, "the server erases the file after the confirmation")
        // Удалено у всех: файл на телефоне тоже стирается.
        let deleted = try XCTUnwrap(MessageFeedItem(json: ["id": "m1", "seq": 2, "contact_id": contact, "direction": "in",
                                                            "created_at": 1_760_500_000, "deleted": true]))
        backend.pages = [MessageFeedPage(items: [deleted], next: 2, more: false)]
        await service.sync()
        XCTAssertNil(service.store.message(id: "m1", contactID: contact)?.attachment)
        XCTAssertFalse(FileManager.default.fileExists(atPath: files.url(for: name).path))
    }

    /// Файла на сервере уже нет — вложение помечается недоступным; расширение файла — из имени или MIME.
    func testGoneAndExtensions() async throws {
        let item = try XCTUnwrap(MessageFeedItem(json: ["id": "m2", "seq": 1, "contact_id": contact, "direction": "in",
                                                         "created_at": 1_760_500_000,
                                                         "attachment": ["id": "srv-2", "kind": "file", "mime": "application/pdf",
                                                                        "name": "Report.pdf", "size": 9, "available": true]]))
        service.shouldAutoDownload = { _ in false }
        backend.pages = [MessageFeedPage(items: [item], next: 1, more: false)]
        await service.sync()
        await service.download(messageID: "m2", contactID: contact)
        let attachment = try XCTUnwrap(service.store.message(id: "m2", contactID: contact)?.attachment)
        XCTAssertTrue(attachment.isGone)
        XCTAssertEqual(attachment.name, "Report.pdf")
        XCTAssertEqual(MessagesService.fileExtension(mime: "application/pdf", name: "Report.pdf"), "pdf")
        XCTAssertEqual(MessagesService.fileExtension(mime: "image/jpeg", name: nil), "jpeg")
        XCTAssertEqual(MessagesService.fileExtension(mime: "video/mp4", name: nil), "mp4")
    }

    /// С4 · Файл больше предела сервера (25 МБ): понятный отказ до загрузки, на сервер ничего не уходит (H-0043).
    func test_С4_TooLargeFileIsRefusedBeforeUpload() async throws {
        // Готовка вложения с боевым пределом сервера.
        let preparer = AttachmentPreparer(files: files, maxBytes: 25 * 1024 * 1024)
        // Разрежённый файл на 26 МБ (места на диске не занимает).
        let big = FileManager.default.temporaryDirectory.appendingPathComponent("big-\(UUID().uuidString).pdf")
        FileManager.default.createFile(atPath: big.path, contents: nil)
        let handle = try FileHandle(forWritingTo: big)
        try handle.truncate(atOffset: 26 * 1024 * 1024)
        try handle.close()
        addTeardownBlock { try? FileManager.default.removeItem(at: big) }
        XCTAssertThrowsError(try preparer.document(big)) { error in
            XCTAssertEqual(error as? AttachmentPrepareError, .tooLarge(25 * 1024 * 1024), "предел называет себя")
        }
        // Голосовое — тот же предел.
        let long = FileManager.default.temporaryDirectory.appendingPathComponent("voice-\(UUID().uuidString).m4a")
        FileManager.default.createFile(atPath: long.path, contents: nil)
        let voiceHandle = try FileHandle(forWritingTo: long)
        try voiceHandle.truncate(atOffset: 26 * 1024 * 1024)
        try voiceHandle.close()
        XCTAssertThrowsError(try preparer.voice(long, durationMs: 10_000)) { error in
            XCTAssertEqual(error as? AttachmentPrepareError, .tooLarge(25 * 1024 * 1024))
        }
        XCTAssertTrue(backend.uploads.isEmpty, "до сервера ничего не ушло")
        XCTAssertTrue(service.store.messages(for: contact).isEmpty, "в истории ничего не появилось")
    }
}
