//
//  GroupChatViewModelTests.swift
//  Inly · Тесты экрана контакта
//
//  Что делает: чат группы (ключ `g:<id>`, C-0051 Ф5в) без сети — в шапке название и «N участников», звонков нет;
//  имя отправителя над входящими (метка контакта, его имя из содержимого, «Участник») и только у первого подряд;
//  «Удалить у всех» чужого — только владельцу и админам; «Пожаловаться» зовёт `POST v1/groups/<id>/reports` с причиной;
//  меня удалили — композера нет, подпись «Вы больше не участник», история остаётся.
//  Упоминания (C-0052): подсказки «@» в группе (кроме меня, имя контакта), выбор вставляет «@Имя », отправка несёт
//  смещения в UTF-16, входящее с упоминанием меня помечается `mentionsMe`.
//  Зачем: правила группы — в модели, а не во вью (ADR-0009); поведение — как GroupChatViewModelTest.kt на Android.
//  Связи: ContactChatViewModel(+Messages), GroupsService, ChatTimelineBuilder, ChatMessageRow; фейки ниже.
//

import XCTest
@testable import GlassesVoice

/// Тесты чата группы.
@MainActor
final class GroupChatViewModelTests: XCTestCase {
    /// id группы теста.
    private let group = "11111111-1111-1111-1111-111111111111"
    /// Я — участник.
    private let meMember = "aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa"
    /// Боря — владелец и мой контакт.
    private let bobMember = "bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb"
    /// Вера — участник, не мой контакт.
    private let veraMember = "cccccccc-cccc-cccc-cccc-cccccccccccc"
    /// Сервер «Общения».
    private var backend: FakeCommunicationBackend!
    /// Сервис «Общения» (метки контактов, закрепы).
    private var service: CommunicationService!
    /// Сервер групп.
    private var groupsBackend: ChatGroups!
    /// Группы.
    private var groups: GroupsService!
    /// Имя набора настроек.
    private let suite = "GroupChatViewModelTests"
    /// Сервер сообщений последнего `chat()`: что ушло на сервер (упоминания).
    private var messagesBackend: FakeMessagesBackend!

    /// Свежие фейки: группа «Family» с владельцем, мной и участником.
    override func setUp() async throws {
        backend = FakeCommunicationBackend()
        let defaults = UserDefaults(suiteName: suite)!
        defaults.removePersistentDomain(forName: suite)
        service = CommunicationService(backend: backend, store: ContactsStore(defaults: defaults))
        service.store.setLabel("Bob", for: "c-bob")
        backend.contactsList = [ContactRecord(id: "c-bob")]
        groupsBackend = ChatGroups()
        groupsBackend.entry = entry(role: .member)
        groups = GroupsService(backend: groupsBackend, engine: nil, fileURL: nil)
        try await groups.refresh()
    }

    /// Группа с тремя участниками и заданной моей ролью.
    private func entry(role: GroupRole) -> GroupEntry {
        let chatGroup = ChatGroup(id: group, title: "Family", photoVersion: nil, myRole: role, myMemberID: meMember,
                                  joinApproval: true, muted: false, memberCount: 3, createdAt: Date(timeIntervalSince1970: 1))
        let members = [
            GroupMember(memberID: meMember, role: role, contactID: nil, me: true, avatarVersion: nil, devices: [1]),
            GroupMember(memberID: bobMember, role: .owner, contactID: "c-bob", me: false, avatarVersion: nil, devices: [1]),
            GroupMember(memberID: veraMember, role: .member, contactID: nil, me: false, avatarVersion: nil, devices: [1]),
        ]
        return GroupEntry(group: chatGroup, members: members)
    }

    /// Модель чата группы; `feed` — записи ленты сервера.
    private func chat(_ feed: [MessageFeedItem] = [], groups serviceGroups: GroupsService? = nil) -> (ContactChatViewModel, MessagesService) {
        let messagesBackend = FakeMessagesBackend()
        self.messagesBackend = messagesBackend
        if !feed.isEmpty { messagesBackend.pages = [MessageFeedPage(items: feed, next: feed.count, more: false)] }
        let messages = MessagesService(backend: messagesBackend, store: MessagesStore(fileURL: nil))
        let model = ContactChatViewModel(contactID: GroupChat.key(group), service: service, messages: messages,
                                         groups: serviceGroups ?? groups)
        return (model, messages)
    }

    /// Запись ленты чужого сообщения группы; `name` — имя, которое отправитель написал сам (`n`).
    private func item(_ id: String, from sender: String, text: String, seq: Int, name: String? = nil,
                      reactions: [String: String] = [:], mentions: [ChatMention]? = nil) throws -> MessageFeedItem {
        var feedItem = try XCTUnwrap(MessageFeedItem(json: [
            "id": id, "seq": seq, "group_id": group, "sender_member_id": sender, "direction": "in", "text": text,
            "created_at": 1_760_500_000 + seq, "reactions": ["mine": NSNull(), "peer": NSNull(), "members": reactions],
        ]))
        feedItem.senderName = name
        feedItem.mentions = mentions
        return feedItem
    }

    /// Строки сообщений ленты.
    private func rows(_ model: ContactChatViewModel) -> [ChatMessageRow] {
        model.entries.compactMap { entry -> ChatMessageRow? in
            if case .message(let row) = entry { return row }
            return nil
        }
    }

    /// В группе нет звонков, в шапке — название и «N участников», звонить нельзя, писать можно.
    func testGroupHeaderHasNoCalls() async {
        service.record(RecentCall(id: "call", outgoing: true, viaLink: false, contactID: GroupChat.key(group), createdAt: Date()))
        let (model, _) = chat()
        await model.onAppear()
        XCTAssertTrue(model.isGroup)
        XCTAssertEqual(model.name, "Family")
        XCTAssertEqual(model.initials, InlyAvatar.initials(of: "Family"), "initials come from the group title")
        XCTAssertEqual(model.subtitle, L10n.Groups.memberCount(3))
        XCTAssertFalse(model.canCall)
        XCTAssertFalse(model.canVideoCall)
        XCTAssertTrue(model.canWrite)
        XCTAssertFalse(model.entries.contains { entry in
            if case .call = entry { return true } else { return false }
        }, "calls of the chat key never reach a group timeline")
    }

    /// Имя отправителя: метка контакта, его имя из содержимого, «Участник»; у второго подряд — nil.
    func testSenderNamesOnlyOnFirstOfRun() async throws {
        let feed = [try item("m1", from: bobMember, text: "Hi", seq: 1),
                    try item("m2", from: bobMember, text: "Again", seq: 2),
                    try item("m3", from: veraMember, text: "Hola", seq: 3, name: "Vera"),
                    try item("m4", from: bobMember, text: "Back", seq: 4),
                    try item("m5", from: veraMember, text: "Hello", seq: 5)]
        let (model, _) = chat(feed)
        await model.onAppear()
        XCTAssertEqual(rows(model).first { $0.id == "m1" }?.senderName, "Bob", "my contact's label wins")
        XCTAssertNil(rows(model).first { $0.id == "m2" }?.senderName, "second in a row has no name")
        XCTAssertEqual(rows(model).first { $0.id == "m3" }?.senderName, "Vera", "a stranger's own name")
        XCTAssertEqual(rows(model).first { $0.id == "m4" }?.senderName, "Bob", "the name comes back after another sender")
        XCTAssertEqual(rows(model).first { $0.id == "m5" }?.senderName, L10n.Groups.memberUnknown, "no name yet — «Member»")
        // Цитата ответа в группе — имя отправителя оригинала, а не название группы.
        let first = try XCTUnwrap(rows(model).first { $0.id == "m1" })
        await model.perform(.reply, on: first)
        model.composerText = "Sure"
        await model.send()
        let reply = try XCTUnwrap(rows(model).last { $0.isMine })
        XCTAssertEqual(reply.quoteTitle, "Bob")
        XCTAssertNil(reply.senderName, "my own messages have no sender line")
    }

    /// Сводка реакций участников — эмодзи по убыванию числа.
    func testMemberReactionsSummary() async throws {
        let feed = [try item("m1", from: bobMember, text: "Hi", seq: 1, reactions: [bobMember: "👍", veraMember: "👍"])]
        let (model, _) = chat(feed)
        await model.onAppear()
        XCTAssertEqual(rows(model).first?.reaction, "👍 2")
    }

    /// «Удалить у всех» чужого — только владельцу и админам; «Пожаловаться» есть у всех участников.
    func testForeignDeleteOnlyForManagers() async throws {
        let (model, _) = chat([try item("m1", from: bobMember, text: "Hi", seq: 1)])
        await model.onAppear()
        let foreign = try XCTUnwrap(rows(model).first)
        XCTAssertFalse(foreign.canDeleteForEveryone, "a member cannot delete someone else's message")
        XCTAssertTrue(foreign.canReport, "anyone can report a group message")
        XCTAssertFalse(foreign.canPin, "a member cannot pin")
        // Админ: чужое удаляется у всех и закрепляется.
        groupsBackend.entry = entry(role: .admin)
        try await groups.refresh(group)
        let managed = try XCTUnwrap(rows(model).first)
        XCTAssertTrue(managed.canDeleteForEveryone)
        XCTAssertTrue(managed.canPin)
        XCTAssertFalse(managed.canEdit, "someone else's message is never editable")
        // Открепить может и админ; снять закреп можно всегда (крестик плашки).
        await model.perform(.pin, on: managed)
        XCTAssertEqual(model.pinnedMessages.map(\.id), ["m1"])
    }

    /// «Пожаловаться»: лист причин и `POST v1/groups/<id>/reports` с причиной; итог — в `notice`.
    func testReportSendsReason() async throws {
        let server = E2eEngineTests.KeyServer()
        let alice = GroupSealedTests.Member(server, "alice")
        alice.contacts = ["c-bob": "bob"]
        let bob = GroupSealedTests.Member(server, "bob")
        for member in [alice, bob] { _ = await member.engine.ready() }
        let recorded = ChatGroups()
        recorded.entry = entry(role: .member)
        let sealedGroups = GroupsService(backend: recorded, engine: alice.engine, fileURL: nil)
        try await sealedGroups.refresh()
        let (model, _) = chat([try item("m1", from: bobMember, text: "Buy now", seq: 1)], groups: sealedGroups)
        await model.onAppear()
        let foreign = try XCTUnwrap(rows(model).first)
        await model.perform(.report, on: foreign)
        XCTAssertEqual(model.reportTarget?.id, "m1", "the reasons sheet opens for this message")
        await model.report(foreign, reason: "abuse")
        XCTAssertNil(model.reportTarget)
        XCTAssertEqual(model.notice, L10n.Groups.reportSent)
        let report = try XCTUnwrap(recorded.reports.first)
        XCTAssertEqual(report.path, "v1/groups/\(group)/reports")
        XCTAssertEqual(report.body?["message_id"] as? String, "m1")
        XCTAssertEqual(report.body?["reason"] as? String, "abuse")
        XCTAssertNotNil(report.body?["envelopes"], "the copy goes to the owner and admins")
    }

    /// Меня удалили: композера нет, подпись «Вы больше не участник», история видна, экран не закрывается.
    func testLeftGroupKeepsHistoryAndBlocksComposer() async throws {
        groupsBackend.entry = nil
        _ = try? await groups.refresh(group)
        let (model, _) = chat([try item("m1", from: bobMember, text: "Hi", seq: 1)])
        await model.onAppear()
        XCTAssertTrue(model.exists, "the screen stays open: history is still here")
        XCTAssertNil(model.groupEntry)
        XCTAssertEqual(model.subtitle, L10n.Groups.chatLeft)
        XCTAssertEqual(model.writeBlockedText, L10n.Groups.chatLeft)
        XCTAssertFalse(model.canWrite)
        XCTAssertEqual(rows(model).map(\.id), ["m1"], "history is not erased")
        XCTAssertNil(rows(model).first?.senderName, "no members — no sender names")
        XCTAssertEqual(model.name, L10n.Groups.chatUntitled, "unknown title — «Group», not «Inly contact» (C-0066)")
    }

    /// Группу удалили или меня удалили при открытом чате: шапка сохраняет название (C-0066).
    func testRemovedGroupKeepsLastTitle() async throws {
        let (model, _) = chat()
        await model.onAppear()
        XCTAssertEqual(model.name, "Family")
        groupsBackend.entry = nil
        _ = try? await groups.refresh(group)
        XCTAssertNil(model.groupEntry)
        XCTAssertEqual(model.name, "Family", "the title survives removal")
        XCTAssertEqual(model.subtitle, L10n.Groups.chatLeft)
    }

    /// Пустая лента: в группе — «напишите первым», а если меня удалили — подсказки нет (писать нельзя).
    func testEmptyHintHiddenAfterRemoval() async throws {
        let (model, _) = chat()
        await model.onAppear()
        XCTAssertEqual(model.emptyText, L10n.Groups.chatEmpty)
        groupsBackend.entry = nil
        _ = try? await groups.refresh(group)
        XCTAssertNil(model.emptyText, "removed from the group — no «write first» above «no longer a member»")
    }

    /// «@» в группе: подсказка с именем контакта-участника, меня в списке нет (C-0052).
    func testMentionSuggestionsInGroup() async throws {
        service.store.setLabel("Боря", for: "c-bob")
        let (model, _) = chat()
        await model.onAppear()
        // Набранное имя — префикс метки контакта (без учёта регистра).
        model.composerText = "Привет @Бо"
        XCTAssertEqual(model.mentionSuggestions, [MentionSuggestion(memberID: bobMember, name: "Боря")])
        // Просто «@» — все участники, кроме меня; у Веры имени нет — «Участник».
        model.composerText = "Привет @"
        XCTAssertEqual(model.mentionSuggestions.map(\.memberID), [bobMember, veraMember])
        XCTAssertEqual(model.mentionSuggestions.last?.name, L10n.Groups.memberUnknown)
        XCTAssertFalse(model.mentionSuggestions.contains { $0.memberID == meMember }, "себя не упоминаю")
        // «@» в середине слова и после закрытия списка подсказок не даёт.
        model.composerText = "почта@адрес"
        XCTAssertTrue(model.mentionSuggestions.isEmpty)
        model.composerText = "Привет @Боря "
        XCTAssertTrue(model.mentionSuggestions.isEmpty, "a space closes the list")
    }

    /// Выбор подсказки вставляет «@Имя » с пробелом, отправка несёт смещения в UTF-16 (C-0052).
    func testPickMentionSendsOffsets() async throws {
        service.store.setLabel("Боря", for: "c-bob")
        let (model, _) = chat()
        await model.onAppear()
        model.composerText = "Привет @Бо"
        let suggestion = try XCTUnwrap(model.mentionSuggestions.first)
        model.pickMention(suggestion)
        XCTAssertEqual(model.composerText, "Привет @Боря ")
        XCTAssertTrue(model.mentionSuggestions.isEmpty, "the list closes after picking")
        await model.send()
        XCTAssertEqual(messagesBackend.sent.last?.mentions,
                       [ChatMention(memberID: bobMember, offset: 7, length: 5)], "offsets are UTF-16 in the sent text")
    }

    /// Входящее с упоминанием меня: строка ленты знает об этом, чужое сообщение без упоминания — нет (C-0052).
    func testIncomingMentionOfMe() async throws {
        let feed = [try item("m1", from: bobMember, text: "@You hi", seq: 1,
                             mentions: [ChatMention(memberID: meMember, offset: 0, length: 4)]),
                    try item("m2", from: bobMember, text: "Hi again", seq: 2)]
        let (model, _) = chat(feed)
        await model.onAppear()
        let list = rows(model)
        XCTAssertEqual(list.first { $0.id == "m1" }?.mentionsMe, true)
        XCTAssertEqual(list.first { $0.id == "m1" }?.mentions.count, 1)
        XCTAssertEqual(list.first { $0.id == "m2" }?.mentionsMe, false)
    }

    /// Подсветка в пузыре: текст не меняется, отрезок «@Имя» — акцентом и полужирным (C-0052).
    func testMentionHighlightInBubble() {
        let text = "Привет @Боря, как дела"
        let highlighted = ChatMessageView.highlighted(text, [ChatMention(memberID: bobMember, offset: 7, length: 5)],
                                                      mentionsMe: true)
        XCTAssertEqual(String(highlighted.characters), text, "the text is unchanged")
        let styled = highlighted.runs.filter { $0.inlinePresentationIntent == .stronglyEmphasized }
        XCTAssertEqual(styled.count, 1, "only the mention is emphasized")
        XCTAssertEqual(styled.first.map { String(highlighted[$0.range].characters) }, "@Боря")
    }
}

/// Фейк сервера групп для чата группы: одна группа и записанные жалобы.
@MainActor
private final class ChatGroups: GroupsBackend {
    /// Группа для `GET /v1/groups/{id}`; nil — меня в ней нет.
    var entry: GroupEntry?
    /// Жалобы: путь и тело запроса.
    private(set) var reports: [(path: String, body: [String: Any]?)] = []

    /// id моих групп.
    func list() async throws -> [String] { entry.map { [$0.group.id] } ?? [] }

    /// Группа с участниками или `group_not_found`.
    func get(_ id: String) async throws -> GroupEntry {
        guard let entry, entry.group.id == id else { throw GroupFailure.notFound }
        return entry
    }

    /// Жалоба запоминается; прочие маршруты — пустой ответ.
    func call(_ method: String, _ path: String, _ body: [String: Any]?) async throws -> [String: Any] {
        if method == "POST", path.hasSuffix("/reports") { reports.append((path, body)) }
        return [:]
    }
}
