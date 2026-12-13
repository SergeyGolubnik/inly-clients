//
//  ChatStickersTests.swift
//  Inly · Тесты «Общения»
//
//  Что делает: стикеры в чате (C-0072, ADR-079) — стикер уходит сообщением с эмодзи и ответом, лист выбора
//  закрывается, ответ сбрасывается, недавние пополняются; отказ отправки — уведомлением экрана; без наборов и при
//  правке сообщения кнопки нет; у строки-стикера нет «Изменить» и копирования, пересылка уходит стикером.
//  Зачем: стикер — ссылка в содержимом, и всё «что можно» с ним решает ядро; проверяем без сети (ADR-0009),
//  как StickerTests на Android.
//  Связи: ContactChatViewModel(+Stickers, +Messages), ChatMessageRow, StickerStore, MessagesService, FakeMessagesBackend;
//  образец — ChatPollsViewModelTests.
//

import XCTest
@testable import GlassesVoice

/// Тесты стикеров на экране чата.
@MainActor
final class ChatStickersTests: XCTestCase {
    /// Собеседник теста.
    private let peer = "c-anna"
    /// Второй контакт — для пересылки.
    private let bob = "c-bob"
    /// Сервер «Общения».
    private var backend: FakeCommunicationBackend!
    /// Сервис «Общения» (контакты и метки).
    private var service: CommunicationService!
    /// Сервер сообщений.
    private var messagesBackend: FakeMessagesBackend!
    /// Сервис сообщений.
    private var messages: MessagesService!
    /// Наборы стикеров на «устройстве».
    private var store: StickerStore!
    /// Папка загруженных наборов и недавних.
    private var dir: URL!
    /// Модель чата.
    private var model: ContactChatViewModel!
    /// Имя набора настроек.
    private let suite = "ChatStickersTests"

    /// Стикер из базового набора.
    private let hello = ChatSticker(pack: "inly", id: "hello", emoji: "👋")

    /// Свежие фейки: два контакта, базовый набор `inly` с двумя стикерами, чат с Анной.
    override func setUp() async throws {
        backend = FakeCommunicationBackend()
        backend.contactsList = [ContactRecord(id: peer), ContactRecord(id: bob)]
        let defaults = UserDefaults(suiteName: suite)!
        defaults.removePersistentDomain(forName: suite)
        service = CommunicationService(backend: backend, store: ContactsStore(defaults: defaults))
        service.store.setLabel("Anna", for: peer)
        service.store.setLabel("Bob", for: bob)
        messagesBackend = FakeMessagesBackend()
        messages = MessagesService(backend: messagesBackend, store: MessagesStore(fileURL: nil))
        model = ContactChatViewModel(contactID: peer, service: service, messages: messages)
        dir = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString)
        try FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true)
        store = StickerStore(baseDir: try baseDir(), dir: dir, backend: { nil })
        model.stickers = store
        await model.onAppear()
    }

    /// Папка вшитого набора: манифест и картинки.
    private func baseDir() throws -> URL {
        let url = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString)
        try FileManager.default.createDirectory(at: url, withIntermediateDirectories: true)
        let manifest = "{\"id\":\"inly\",\"v\":1,\"title\":{\"ru\":\"Кит\"},\"cover\":\"hello\","
            + "\"stickers\":[{\"i\":\"hello\",\"e\":\"👋\"},{\"i\":\"love\",\"e\":\"❤️\"}]}"
        try Data(manifest.utf8).write(to: url.appendingPathComponent("manifest.json"))
        try Data([1, 2, 3]).write(to: url.appendingPathComponent("hello.webp"))
        try Data([4, 5, 6]).write(to: url.appendingPathComponent("love.webp"))
        return url
    }

    /// Входящее сообщение в хранилище: на него отвечаем стикером.
    @discardableResult
    private func insertIncoming(id: String = "m1") -> ChatMessage {
        let message = ChatMessage(id: id, clientID: nil, contactID: peer, outgoing: false, text: "Привет",
                                  createdAt: Date(timeIntervalSince1970: 10))
        messages.store.insert(message)
        return message
    }

    /// Своё сообщение-стикер в хранилище: `outgoing` — моё, `sticker` — стикер.
    @discardableResult
    private func insertSticker(id: String = "s1", outgoing: Bool = true) -> ChatMessage {
        var message = ChatMessage(id: id, clientID: nil, contactID: peer, outgoing: outgoing, text: hello.emoji,
                                  createdAt: Date(timeIntervalSince1970: 20))
        message.sticker = hello
        messages.store.insert(message)
        return message
    }

    /// Строка ленты по сообщению.
    private func row(_ message: ChatMessage) -> ChatMessageRow {
        ChatMessageRow(message: message, peerName: "Anna", replied: nil)
    }

    /// (а) Кнопка композера открывает лист; стикер уходит сообщением с эмодзи и ответом, лист закрыт, ответ сброшен,
    /// стикер попал в недавние.
    func testSendStickerGoesAsMessageWithReply() async throws {
        let incoming = insertIncoming()
        XCTAssertTrue(model.canStickers, "наборы есть и чат доступен — кнопка есть")
        model.reply(row(incoming))
        model.openStickers()
        XCTAssertTrue(model.stickerSheetShown, "кнопка-смайлик открывает лист выбора")
        await model.sendSticker(hello)
        let sent = try XCTUnwrap(messagesBackend.sent.last, "стикер ушёл на сервер")
        XCTAssertEqual(sent.sticker, hello, "в содержимом — ссылка на стикер")
        XCTAssertEqual(sent.text, "👋", "запасной текст — эмодзи стикера")
        XCTAssertEqual(sent.replyTo, incoming.id, "стикер — ответ на выбранное сообщение")
        XCTAssertFalse(sent.forwarded)
        XCTAssertFalse(model.stickerSheetShown, "лист закрыт после выбора")
        XCTAssertNil(model.replyingToID, "полоска ответа сброшена")
        XCTAssertEqual(store.recent.first, hello, "стикер попал в недавние")
        XCTAssertEqual(messages.store.messages(for: peer).last?.sticker, hello, "в ленте — своё сообщение-стикер")
    }

    /// (б) Отказ отправки — уведомление экрана, как у текста; недавние всё равно пополнены.
    func testSendStickerFailureShowsNotice() async throws {
        messagesBackend.sendFailure = .network("offline")
        await model.sendSticker(hello)
        XCTAssertNotNil(model.notice, "отказ виден уведомлением над композером")
        XCTAssertEqual(store.recent.first, hello, "выбор запомнен, даже если не ушло")
    }

    /// (в) Без наборов и при правке сообщения кнопки и листа нет.
    func testNoStickersOrEditingHidesSheet() async throws {
        let plain = ContactChatViewModel(contactID: peer, service: service, messages: messages)
        await plain.onAppear()
        plain.openStickers()
        XCTAssertFalse(plain.canStickers, "без StickerStore кнопки нет")
        XCTAssertFalse(plain.stickerSheetShown, "лист не открывается")
        let editing = insertSticker()
        model.editingID = editing.id
        XCTAssertFalse(model.canStickers, "при правке сообщения кнопки нет")
        model.openStickers()
        XCTAssertFalse(model.stickerSheetShown, "при правке лист не открывается")
    }

    /// (г) Строка-стикер: текста в пузыре нет, копирования и правки нет, пересылка есть.
    func testStickerRowHasNoCopyOrEdit() throws {
        let stickerRow = row(insertSticker())
        XCTAssertEqual(stickerRow.sticker, hello)
        XCTAssertEqual(stickerRow.text, "", "эмодзи не рисуется текстом пузыря")
        XCTAssertNil(stickerRow.copyText, "копировать стикер нечего")
        XCTAssertFalse(stickerRow.canEdit, "стикер не правится")
        XCTAssertTrue(stickerRow.canForward, "пересылка у стикера есть")
        XCTAssertTrue(stickerRow.canReply)
        XCTAssertTrue(stickerRow.canReact)
        // Удалённый стикер — не стикер: строка показывает «Сообщение удалено».
        var deleted = insertSticker(id: "s2")
        deleted.deleted = true
        messages.store.insert(deleted)
        let deletedRow = row(deleted)
        XCTAssertNil(deletedRow.sticker, "удалённое — без картинки")
        XCTAssertEqual(deletedRow.text, L10n.Chat.messageDeleted)
    }

    /// (д) Пересылка стикера уходит стикером с меткой «Переслано», без перезаливки и текста эмодзи.
    func testForwardSendsSticker() async throws {
        let stickerRow = row(insertSticker())
        await model.forward(stickerRow, to: bob)
        let sent = try XCTUnwrap(messagesBackend.sent.last, "пересылка ушла")
        XCTAssertEqual(sent.sticker, hello, "пересылается ссылка на стикер")
        XCTAssertTrue(sent.forwarded, "метка «Переслано»")
    }
}
