//
//  ContactChatViewModelTests.swift
//  Inly · Тесты «Общения»
//
//  Что делает: экран контакта «как в WhatsApp» — шапка (имя, «Говорит на: …», «печатает…», «в сети»), лента звонков и
//  сообщений этого контакта по времени, «Позвонить» с языком контакта, нельзя звонить заблокированному, удалённый
//  контакт закрывает экран; 2.0-B — отправка с цитатой, изменение, черновик, перевод с 402, блок вместо композера.
//  Зачем: владелец 12.10 — сначала контакт, в нём всё; план «Общение», фаза 4b.
//  Связи: ContactChatViewModel, CommunicationService, FakeCommunicationBackend, ChatTimelineItem.
//

import XCTest
@testable import GlassesVoice

/// Тесты экрана контакта.
@MainActor
final class ContactChatViewModelTests: XCTestCase {
    /// Сервер «Общения».
    private var backend: FakeCommunicationBackend!
    /// Сервис «Общения».
    private var service: CommunicationService!
    /// Имя набора настроек.
    private let suite = "ContactChatViewModelTests"

    /// Контакт «Анна» с двумя звонками и чужой звонок.
    override func setUp() async throws {
        backend = FakeCommunicationBackend()
        let defaults = UserDefaults(suiteName: suite)!
        defaults.removePersistentDomain(forName: suite)
        service = CommunicationService(backend: backend, store: ContactsStore(defaults: defaults))
        service.store.setLabel("Anna Petrova", for: "c1")
        backend.contactsList = [ContactRecord(id: "c1")]
        [
            RecentCall(id: "new", outgoing: true, viaLink: false, contactID: "c1", createdAt: Date()),
            RecentCall(id: "other", outgoing: true, viaLink: true, createdAt: Date()),
            RecentCall(id: "old", outgoing: false, viaLink: false, contactID: "c1", createdAt: Date(timeIntervalSinceNow: -3600)),
        ].reversed().forEach(service.record)
    }

    /// Шапка, лента по времени, звонок.
    func testHeaderTimelineAndCall() async {
        let model = ContactChatViewModel(contactID: "c1", service: service)
        await model.onAppear()
        XCTAssertEqual(model.name, "Anna Petrova")
        XCTAssertNil(model.subtitle, "языка собеседника в шапке нет (ADR-025)")
        // Звонки ленты (без разделителей дней).
        let calls = model.entries.compactMap { entry -> ChatTimelineItem? in
            if case .call(let item) = entry { return item }
            return nil
        }
        XCTAssertEqual(calls.map(\.id), ["old", "new"], "only this contact's calls, oldest first")
        XCTAssertEqual(calls.last?.isMine, true)
        XCTAssertFalse(model.messagesEnabled, "no messages service — calls only, as in 2.0")
        XCTAssertEqual(model.emptyText, L10n.Communication.chatEmpty)
        model.call()
        XCTAssertEqual(model.callSetup, .contact(id: "c1", name: "Anna Petrova"))
    }

    /// Заблокированному не звонят; удалённый контакт — экран закрывается.
    func testBlockedAndDeleted() async throws {
        let model = ContactChatViewModel(contactID: "c1", service: service)
        await model.onAppear()
        try await service.setBlocked(true, contactID: "c1")
        XCTAssertFalse(model.canCall)
        model.call()
        XCTAssertNil(model.callSetup)
        try await service.delete(contactID: "c1")
        XCTAssertFalse(model.exists)
    }

    /// Модель с сервисом сообщений; `files` — папка вложений (пересылка файла).
    private func chatModel(backend messagesBackend: FakeMessagesBackend, files: AttachmentFiles? = nil,
                           copied: ((String) -> Void)? = nil) -> (ContactChatViewModel, MessagesService) {
        let messages = MessagesService(backend: messagesBackend, store: MessagesStore(fileURL: nil, files: files))
        let model = ContactChatViewModel(contactID: "c1", service: service, messages: messages, copyToPasteboard: copied ?? { _ in })
        return (model, messages)
    }

    /// Личный чат: «@» подсказок не даёт — упоминания только в группе (C-0052).
    func testNoMentionSuggestionsInPersonalChat() async {
        let (model, _) = chatModel(backend: FakeMessagesBackend())
        await model.onAppear()
        model.composerText = "Привет @"
        XCTAssertTrue(model.mentionSuggestions.isEmpty)
        model.composerText = "Привет @Ан"
        XCTAssertTrue(model.mentionSuggestions.isEmpty)
    }

    /// Отправка с цитатой, черновик чистится; изменение своего сохраняет новый текст и возвращает черновик.
    func testSendReplyAndEdit() async throws {
        let messagesBackend = FakeMessagesBackend()
        messagesBackend.pages = [MessageFeedPage(items: [FakeMessagesBackend.incoming(id: "m1", seq: 1, contactID: "c1", text: "Hola")],
                                                 next: 1, more: false)]
        let (model, messages) = chatModel(backend: messagesBackend)
        await model.onAppear()
        XCTAssertTrue(model.canWrite)
        XCTAssertEqual(messages.openChatID, "c1")
        let incoming = try XCTUnwrap(model.entries.compactMap { entry -> ChatMessageRow? in
            if case .message(let row) = entry { return row }
            return nil
        }.first)
        await model.perform(.reply, on: incoming)
        XCTAssertEqual(model.accessoryTitle, L10n.Chat.composerReplyTo("Anna Petrova"))
        model.composerText = "Sure"
        XCTAssertEqual(messages.store.draft(for: "c1"), "Sure", "the draft is saved as you type")
        await model.send()
        XCTAssertEqual(messagesBackend.sent.last?.replyTo, "m1")
        XCTAssertEqual(model.composerText, "")
        XCTAssertNil(model.replyingToID)
        XCTAssertEqual(messages.store.draft(for: "c1"), "")
        // Изменение своего.
        model.composerText = "draft"
        let own = try XCTUnwrap(model.entries.compactMap { entry -> ChatMessageRow? in
            if case .message(let row) = entry, row.isMine { return row }
            return nil
        }.last)
        await model.perform(.edit, on: own)
        XCTAssertEqual(model.composerText, "Sure")
        XCTAssertEqual(model.accessoryTitle, L10n.Chat.composerEditing)
        model.composerText = "Sure, at 8"
        await model.send()
        XCTAssertEqual(messagesBackend.edits.last?.text, "Sure, at 8")
        XCTAssertEqual(model.composerText, "draft", "the draft comes back after editing")
        model.onDisappear()
        XCTAssertNil(messages.openChatID)
    }

    /// Быстрое сообщение не забирает цитату и черновик, не уходит дважды или после смены адресата.
    func testArrivalPreservesDraftAndValidatesOpenChat() async throws {
        let outbox = FakeMessagesBackend()
        let (model, messages) = chatModel(backend: outbox)
        defer { messages.cleaner.stop() }
        await model.onAppear()
        let phrase = try XCTUnwrap(model.arrivalPhrases.first)
        XCTAssertEqual(phrase, L10n.Chat.arrivalHome)
        XCTAssertEqual(model.arrivalPhrases.count, Set(model.arrivalPhrases).count)
        messages.openChatID = "elsewhere"
        await model.sendArrival(phrase)
        XCTAssertTrue(outbox.sent.isEmpty)
        messages.openChatID = model.contactID
        let incoming = ChatMessage(id: "m1", contactID: model.contactID, outgoing: false, text: "OK?", createdAt: Date())
        messages.store.insert(incoming)
        model.reply(ChatMessageRow(message: incoming, peerName: "Anna", replied: nil))
        model.composerText = "draft"
        await model.sendArrival(phrase)
        await model.sendArrival(phrase)
        XCTAssertEqual(outbox.sent.count, 1)
        XCTAssertEqual(outbox.sent.first?.contactID, model.contactID)
        XCTAssertNil(outbox.sent.first?.replyTo)
        XCTAssertEqual(model.replyingToID, incoming.id)
        XCTAssertEqual(model.composerText, "draft")
        XCTAssertEqual(messages.store.draft(for: model.contactID), "draft")
        try await service.setBlocked(true, contactID: model.contactID)
        XCTAssertTrue(model.arrivalPhrases.isEmpty)
        try await service.setBlocked(false, contactID: model.contactID)
        model.onDisappear()
        XCTAssertTrue(model.arrivalPhrases.isEmpty)
    }

    /// Копировать — видимый текст сообщения; перевода по касанию в Inly нет (ADR-025).
    func testCopyTakesTheVisibleText() async throws {
        let messagesBackend = FakeMessagesBackend()
        var copied: String?
        let (model, _) = chatModel(backend: messagesBackend, copied: { copied = $0 })
        messagesBackend.pages = [MessageFeedPage(items: [FakeMessagesBackend.incoming(id: "m1", seq: 1, contactID: "c1", text: "Hola")],
                                                 next: 1, more: false)]
        await model.onAppear()
        let row = try XCTUnwrap(model.entries.compactMap { entry -> ChatMessageRow? in
            if case .message(let row) = entry { return row }
            return nil
        }.first)
        await model.perform(.copy, on: row)
        XCTAssertEqual(copied, "Hola")
    }

    /// Шапка: «печатает…» и «в сети»; блок — подпись вместо композера.
    func testHeaderPresenceAndBlockedComposer() async throws {
        let (model, messages) = chatModel(backend: FakeMessagesBackend())
        await model.onAppear()
        messages.handle(.typing(contactID: "c1", on: true))
        XCTAssertEqual(model.subtitle, L10n.Chat.headerTyping)
        messages.handle(.typing(contactID: "c1", on: false))
        messages.handle(.presence(contactID: "c1", PeerPresence(online: true)))
        XCTAssertEqual(model.subtitle, L10n.Chat.headerOnline)
        try await service.setBlocked(true, contactID: "c1")
        XCTAssertFalse(model.canWrite)
        XCTAssertEqual(model.writeBlockedText, L10n.Chat.composerBlocked)
    }

    /// ERR-0228: клавиатура вернула отправленный текст в поле — поле очищается снова, черновик пуст; новый текст не трогается.
    func testSendClearsRestoredText() async throws {
        let (model, messages) = chatModel(backend: FakeMessagesBackend())
        await model.onAppear()
        model.composerText = "Hello"
        await model.send()
        model.composerText = "Hello "
        try await Task.sleep(for: .milliseconds(600))
        XCTAssertEqual(model.composerText, "")
        XCTAssertEqual(messages.store.draft(for: "c1"), "")
        model.composerText = "Next"
        try await Task.sleep(for: .milliseconds(200))
        XCTAssertEqual(model.composerText, "Next", "a new text is kept")
    }

    /// 15.10: касание цитаты — прокрутка и подсветка исходного; закреп — одно сообщение, отметка в строке, плашка.
    func testQuoteJumpAndPin() async throws {
        let messagesBackend = FakeMessagesBackend()
        messagesBackend.pages = [MessageFeedPage(items: [FakeMessagesBackend.incoming(id: "m1", seq: 1, contactID: "c1", text: "Hola")],
                                                 next: 1, more: false)]
        let (model, _) = chatModel(backend: messagesBackend)
        await model.onAppear()
        let incoming = try XCTUnwrap(rows(model).first)
        await model.perform(.reply, on: incoming)
        model.composerText = "Sure"
        await model.send()
        let reply = try XCTUnwrap(rows(model).first { $0.isMine })
        XCTAssertEqual(reply.replyToID, "m1")
        await model.perform(.openQuote, on: reply)
        XCTAssertEqual(model.scrollRequest, ChatTimelineEntry.messageEntryID("m1"))
        XCTAssertEqual(model.highlightedMessageID, "m1")
        XCTAssertEqual(rows(model).first { $0.id == "m1" }?.highlighted, true, "the row itself carries the highlight")
        await model.perform(.pin, on: incoming)
        XCTAssertEqual(model.pinnedMessages.map(\.id), ["m1"])
        XCTAssertEqual(rows(model).first { $0.id == "m1" }?.isPinned, true)
        // Второй закреп прежний не снимает (C-0056): на плашке самые новые первыми.
        await model.perform(.pin, on: reply)
        XCTAssertEqual(model.pinnedMessages.map(\.id), [reply.id, "m1"])
        model.unpin("m1")
        XCTAssertEqual(model.pinnedMessages.map(\.id), [reply.id])
        await model.perform(.pin, on: incoming)
        model.unpinAll()
        XCTAssertTrue(model.pinnedMessages.isEmpty)
    }

    /// С4 · Лимит длины: текст длиннее предела не уходит, поле остаётся с текстом и подсказкой (H-0043).
    func test_С4_TooLongTextIsNotSent() async throws {
        let messagesBackend = FakeMessagesBackend()
        let (model, _) = chatModel(backend: messagesBackend)
        await model.onAppear()
        // Набранный текст длиннее предела сервера (запасное значение — 2000 знаков).
        let long = String(repeating: "я", count: MessagesTuning.fallbackMaxChars + 1)
        model.composerText = long
        await model.send()
        XCTAssertEqual(model.notice, L10n.Chat.failureTooLong)
        XCTAssertTrue(messagesBackend.sent.isEmpty, "предел длины — отказ до отправки")
        XCTAssertEqual(model.composerText, long, "набранный текст остаётся в поле")
        model.composerText = String(repeating: "я", count: MessagesTuning.fallbackMaxChars)
        await model.send()
        XCTAssertEqual(messagesBackend.sent.count, 1, "ровно предел — отправляется")
    }

    /// С3 · Чужое сообщение: «изменить» и «удалить у всех» недоступны, сервер ничего не получает (H-0043).
    func test_С3_ForeignMessageCannotBeEdited() async throws {
        let messagesBackend = FakeMessagesBackend()
        messagesBackend.pages = [MessageFeedPage(items: [FakeMessagesBackend.incoming(id: "m1", seq: 1, contactID: "c1", text: "Hola")],
                                                 next: 1, more: false)]
        let (model, _) = chatModel(backend: messagesBackend)
        await model.onAppear()
        let foreign = try XCTUnwrap(rows(model).first)
        XCTAssertFalse(foreign.isMine)
        XCTAssertFalse(foreign.canEdit, "чужое не правится")
        XCTAssertFalse(foreign.canDeleteForEveryone, "чужое нельзя удалить у всех")
        XCTAssertTrue(foreign.canReply)
        await model.perform(.edit, on: foreign)
        XCTAssertNil(model.editingID)
        await model.deleteForEveryone(foreign)
        XCTAssertTrue(messagesBackend.deletions.isEmpty, "пункта «удалить у всех» у чужого нет")
        XCTAssertTrue(messagesBackend.edits.isEmpty)
    }

    /// С2 · Переход к оригиналу: оригинала нет в локальной истории — цитата без перехода, лента цела (H-0043);
    /// ответ на исчезнувшее показывает «Сообщение исчезло» (C-0068, H-0090).
    func test_С2_MissingOriginalBreaksNothing() async throws {
        let messagesBackend = FakeMessagesBackend()
        // Ответ на сообщение, которого на этом iPhone уже нет.
        let reply = try XCTUnwrap(MessageFeedItem(json: ["id": "m2", "seq": 2, "contact_id": "c1", "direction": "in",
                                                         "text": "Ответ", "reply_to": "gone", "created_at": 1_760_500_100]))
        messagesBackend.pages = [MessageFeedPage(items: [FakeMessagesBackend.incoming(id: "m1", seq: 1, contactID: "c1", text: "Hola"), reply],
                                                 next: 2, more: false)]
        let (model, _) = chatModel(backend: messagesBackend)
        await model.onAppear()
        let answer = try XCTUnwrap(rows(model).first { $0.id == "m2" })
        XCTAssertNil(answer.replyToID, "оригинала нет — цитата не ведёт к нему")
        XCTAssertEqual(answer.quoteText, L10n.Chat.messageVanished, "ответ на исчезнувшее — «Сообщение исчезло»")
        let before = model.entries.count
        await model.perform(.openQuote, on: answer)
        XCTAssertNil(model.scrollRequest, "переходить некуда")
        XCTAssertNil(model.highlightedMessageID)
        XCTAssertEqual(model.entries.count, before, "лента не пострадала")
    }

    /// С1 · Пересылка текста: копия помечена «Переслано», список — контакты, кроме этого (H-0043).
    func test_С1_ForwardMarksTheCopy() async throws {
        backend.contactsList = [ContactRecord(id: "c1"), ContactRecord(id: "c2")]
        service.store.setLabel("Bob", for: "c2")
        let messagesBackend = FakeMessagesBackend()
        messagesBackend.pages = [MessageFeedPage(items: [FakeMessagesBackend.incoming(id: "m1", seq: 1, contactID: "c1", text: "Hola")],
                                                 next: 1, more: false)]
        let (model, _) = chatModel(backend: messagesBackend)
        await model.onAppear()
        let row = try XCTUnwrap(rows(model).first)
        model.forward(row)
        XCTAssertEqual(model.forwardTarget?.id, "m1")
        XCTAssertEqual(model.forwardCandidates.map(\.id), ["c2"], "переслать можно другому, не этому")
        // Как в листе: dismiss() обнуляет forwardTarget раньше Task (ERR-0060).
        model.forwardTarget = nil
        await model.forward(row, to: "c2")
        XCTAssertEqual(messagesBackend.sent.last?.contactID, "c2")
        XCTAssertEqual(messagesBackend.sent.last?.text, "Hola")
        XCTAssertEqual(messagesBackend.sent.last?.forwarded, true, "сервер получает метку «переслано»")
        // У получателя над пузырём та же метка.
        let received = ChatMessage(id: "f1", contactID: "c2", outgoing: false, text: "Hola", forwarded: true, createdAt: Date())
        XCTAssertEqual(ChatMessageRow(message: received, peerName: "Anna", replied: nil).header, L10n.Chat.messageForwarded)
    }

    /// С2 · Пересылка вложения: файл загружается на сервер заново с этого телефона (H-0043).
    func test_С2_ForwardedAttachmentIsUploadedAgain() async throws {
        backend.contactsList = [ContactRecord(id: "c1"), ContactRecord(id: "c2")]
        // Папка вложений теста.
        let files = AttachmentFiles(directory: FileManager.default.temporaryDirectory.appendingPathComponent("fwd-\(UUID().uuidString)"))
        addTeardownBlock { files.removeAll() }
        let messagesBackend = FakeMessagesBackend()
        let (model, messages) = chatModel(backend: messagesBackend, files: files)
        await model.onAppear()
        // Своё фото в истории (файл уже на телефоне).
        let name = try files.write(Data(repeating: 7, count: 6), extension: "jpg")
        messages.store.insert(ChatMessage(id: "own", contactID: "c1", outgoing: true, createdAt: Date(), delivery: .sent,
                                          attachment: ChatAttachment(kind: .image, mime: "image/jpeg", size: 6, localFile: name)))
        let row = try XCTUnwrap(rows(model).first { $0.id == "own" })
        XCTAssertEqual(row.attachmentKind, .image)
        model.forward(row)
        await model.forward(to: "c2")
        let forwarded = try XCTUnwrap(messagesBackend.sent.last)
        XCTAssertEqual(forwarded.contactID, "c2")
        XCTAssertEqual(forwarded.forwarded, true)
        XCTAssertEqual(forwarded.attachmentID, "att-1", "файл перезалит, а не переслан по старой ссылке")
        XCTAssertEqual(messagesBackend.parts["att-1"]?.reduce(0) { $0 + $1.count }, 6)
        let copy = try XCTUnwrap(messages.store.messages(for: "c2").last?.attachment)
        XCTAssertNotEqual(copy.localFile, name, "у копии свой файл")
        XCTAssertEqual(try Data(contentsOf: files.url(for: XCTUnwrap(copy.localFile))), Data(repeating: 7, count: 6))
    }

    /// Личный чат: выбор срока в листе шлёт сервисное сообщение с таймером; тот же срок — новой отправки нет (C-0068).
    func testPickDisappearTimerSendsServiceLine() async {
        let messagesBackend = FakeMessagesBackend()
        let (model, _) = chatModel(backend: messagesBackend)
        await model.onAppear()
        XCTAssertEqual(model.disappearTimer, 0)
        XCTAssertTrue(model.canChangeTimer, "в личном чате таймер меняет любой из двоих")
        await model.pickDisappear(DisappearTimer.week)
        XCTAssertEqual(messagesBackend.sent.last?.disappearSet, DisappearTimer.week)
        XCTAssertEqual(model.disappearTimer, DisappearTimer.week)
        // Тот же срок — ничего не шлётся.
        let sent = messagesBackend.sent.count
        await model.pickDisappear(DisappearTimer.week)
        XCTAssertEqual(messagesBackend.sent.count, sent, "тот же таймер — не шлётся")
        // Лист открывается только при праве менять и отдаёт срок параметром, а не из модели (ERR-0060).
        model.openDisappearSheet()
        XCTAssertTrue(model.showsDisappearSheet)
    }

    /// Строки сообщений ленты.
    private func rows(_ model: ContactChatViewModel) -> [ChatMessageRow] {
        model.entries.compactMap { entry -> ChatMessageRow? in
            if case .message(let row) = entry { return row }
            return nil
        }
    }

    /// «Камера» в чате контакта: доступ запрещён — подсказка «Настройки» вместо пустой камеры (ERR-0241).
    func testCameraDenied() async {
        let model = ContactChatViewModel(contactID: "c1", service: service)
        model.cameraAccess = { false }
        model.chooseCamera()
        _ = await BackendStub.waitUntil { model.notice != nil }
        XCTAssertEqual(model.notice, L10n.Chat.attachCameraDenied)
        XCTAssertTrue(model.noticeOpensSettings, "the banner button opens Settings")
        XCTAssertFalse(model.cameraShown)
    }
}
