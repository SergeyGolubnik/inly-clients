//
//  LinkPreviewChatTests.swift
//  Inly · Тесты превью ссылок в чате
//
//  Что проверяет: карточку превью в пузыре (сообщение со ссылкой, картинка превью — часть карточки, а не фото),
//  отправку с готовым черновиком (текст и картинка вложением), крестик плашки над полем ввода (C-0053, ADR-073).
//

import XCTest
@testable import GlassesVoice

/// Тесты превью ссылок в чате.
@MainActor
final class LinkPreviewChatTests: XCTestCase {
    /// Ссылка из текста сообщения.
    private let link = "https://example.org/a"
    /// Сервер «Общения».
    private var backend: FakeCommunicationBackend!
    /// Сервис «Общения».
    private var service: CommunicationService!

    /// Контакт «Анна», которому пишем.
    override func setUp() async throws {
        backend = FakeCommunicationBackend()
        let suite = "LinkPreviewChatTests"
        let defaults = UserDefaults(suiteName: suite)!
        defaults.removePersistentDomain(forName: suite)
        service = CommunicationService(backend: backend, store: ContactsStore(defaults: defaults))
        service.store.setLabel("Anna Petrova", for: "c1")
        backend.contactsList = [ContactRecord(id: "c1")]
    }

    /// (а) Сообщение с превью и картинкой превью: карточка у строки есть, фото-пузыря нет.
    func testRowCarriesPreviewInsteadOfPhotoBubble() {
        var message = ChatMessage(id: "m1", clientID: nil, contactID: "c1", outgoing: false, text: "смотри \(link)",
                                  replyTo: nil, createdAt: Date())
        message.attachment = ChatAttachment(kind: .image, mime: "image/jpeg", size: 3, width: 600, height: 400, localFile: "p.jpg")
        message.linkPreview = LinkPreview(url: link, title: "Заголовок", image: true)
        let row = ChatMessageRow(message: message, peerName: "Anna Petrova", replied: nil)
        XCTAssertEqual(row.linkPreview?.url, link)
        XCTAssertNotNil(row.linkImage, "картинка превью уходит в карточку")
        XCTAssertNil(row.attachment, "фото-пузыря у картинки превью нет")
    }

    /// (б) Отправка с готовым черновиком без картинки: превью уходит с сообщением.
    func testSendCarriesTheBuiltPreview() async throws {
        let (model, messagesBackend) = chatModel()
        model.linkDrafts = drafts()
        await model.onAppear()
        model.composerText = "смотри \(link)"
        // Плашка сразу показывает загрузку, затем — заголовок страницы.
        XCTAssertEqual(model.linkPreviewBar?.loading, true)
        let built = await BackendStub.waitUntil { model.linkPreviewBar?.loading == false }
        XCTAssertTrue(built)
        XCTAssertEqual(model.linkPreviewBar?.title, "Заголовок")
        await model.send()
        XCTAssertNil(model.linkPreviewBar, "плашка ушла вместе с сообщением")
        XCTAssertEqual(messagesBackend.sent.last?.linkPreview?.url, link)
        XCTAssertNil(messagesBackend.sent.last?.attachmentID, "картинки не было — сообщение текстом")
    }

    /// (в) Крестик плашки: плашка исчезает и для этой же ссылки больше не появляется.
    func testDismissHidesThePreviewForTheSameLink() async throws {
        let (model, _) = chatModel()
        model.linkDrafts = drafts()
        await model.onAppear()
        model.composerText = "смотри \(link)"
        let built = await BackendStub.waitUntil { model.linkPreviewBar?.loading == false }
        XCTAssertTrue(built)
        model.dismissLinkPreview()
        XCTAssertNil(model.linkPreviewBar)
        // Текст с той же ссылкой дальше: плашка не возвращается.
        model.composerText = "смотри \(link) и правда"
        XCTAssertNil(model.linkPreviewBar)
    }

    /// Картинка превью уходит вложением сообщения, `img` в превью — true (ADR-073).
    func testSendWithPreviewImageUploadsItAsAttachment() async throws {
        let directory = FileManager.default.temporaryDirectory.appendingPathComponent("LinkPreviewChatTests-\(UUID().uuidString)")
        defer { try? FileManager.default.removeItem(at: directory) }
        let files = AttachmentFiles(directory: directory)
        let name = try files.write(Data(repeating: 7, count: 6), extension: "jpg")
        let (model, messagesBackend) = chatModel(files: files)
        model.linkDrafts = drafts(image: Data(repeating: 7, count: 6), prepare: { _ in
            ChatAttachment(kind: .image, mime: "image/jpeg", size: 6, localFile: name)
        })
        await model.onAppear()
        model.composerText = "смотри \(link)"
        let built = await BackendStub.waitUntil { model.linkPreviewBar?.loading == false }
        XCTAssertTrue(built)
        await model.send()
        let sent = try XCTUnwrap(messagesBackend.sent.last)
        XCTAssertEqual(sent.linkPreview?.image, true)
        XCTAssertEqual(sent.attachmentID, "att-1", "картинка превью — вложение сообщения")
        XCTAssertEqual(messagesBackend.parts["att-1"]?.reduce(0) { $0 + $1.count }, 6)
    }

    /// Модель чата над сервисом сообщений; `files` — папка вложений.
    private func chatModel(files: AttachmentFiles? = nil) -> (ContactChatViewModel, FakeMessagesBackend) {
        let messagesBackend = FakeMessagesBackend()
        let messages = MessagesService(backend: messagesBackend, store: MessagesStore(fileURL: nil, files: files))
        let model = ContactChatViewModel(contactID: "c1", service: service, messages: messages)
        return (model, messagesBackend)
    }

    /// Черновики превью с загрузчиком-двойником: заголовок «Заголовок», картинка — если задана.
    private func drafts(image: Data? = nil, prepare: @escaping (Data) throws -> ChatAttachment = { _ in
        ChatAttachment(kind: .image, mime: "image/jpeg", size: 3, localFile: "p.jpg")
    }) -> LinkPreviewDrafts {
        LinkPreviewDrafts(loader: FakeLoader(image: image), prepare: prepare, isEnabled: { true })
    }

    /// Загрузчик-двойник: страница с заголовком и сайтом; картинка — если задана.
    private final class FakeLoader: LinkPreviewLoading, @unchecked Sendable {
        /// Байты картинки; nil — без картинки.
        private let image: Data?

        /// Загрузчик с картинкой `image`.
        init(image: Data?) {
            self.image = image
        }

        /// Превью ссылки без сети.
        func load(_ url: String) async -> LoadedLinkPreview? {
            LoadedLinkPreview(preview: LinkPreview(url: url, title: "Заголовок", site: "example.org"), image: image)
        }
    }
}
