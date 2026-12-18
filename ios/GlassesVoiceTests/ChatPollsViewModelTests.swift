//
//  ChatPollsViewModelTests.swift
//  Inly · Тесты «Общения»
//
//  Что делает: опросы в чате группы (C-0070, ADR-077) — опрос уходит сообщением «📊 вопрос» с вариантами и лист
//  создания закрывается; карточка строки ленты считает проценты и прячет текст пузыря; голос уходит тихим сервисным
//  сообщением; закрытый опрос голосов не принимает, чужой закрыть нельзя; в анонимном опросе списка проголосовавших нет.
//  Зачем: итог опроса видят все участники группы, а правило «после своего голоса / после закрытия / автору» считает
//  ядро — проверяем без сети (ADR-0009), как PollsTest.kt на Android.
//  Связи: ContactChatViewModel(+Polls), ChatPollUi/ChatPollVoters, MessagesService, FakeMessagesBackend;
//  образец — ChatScheduleViewModelTests, GroupChatViewModelTests.
//

import XCTest
@testable import GlassesVoice

/// Тесты опросов на экране группы.
@MainActor
final class ChatPollsViewModelTests: XCTestCase {
    /// id группы теста.
    private let group = "22222222-2222-2222-2222-222222222222"
    /// Я — участник.
    private let meMember = "aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa"
    /// Боря — мой контакт.
    private let bobMember = "bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb"
    /// Вера — участник, не мой контакт.
    private let veraMember = "cccccccc-cccc-cccc-cccc-cccccccccccc"
    /// Сервер «Общения».
    private var backend: FakeCommunicationBackend!
    /// Сервис «Общения» (метки контактов).
    private var service: CommunicationService!
    /// Сервер групп.
    private var groupsBackend: PollGroups!
    /// Группы.
    private var groups: GroupsService!
    /// Имя набора настроек.
    private let suite = "ChatPollsViewModelTests"

    /// Чат группы.
    private var chatKey: String { GroupChat.key(group) }

    /// Свежие фейки: группа «Family» с владельцем, мной и участником; Боря — мой контакт «Bob».
    override func setUp() async throws {
        backend = FakeCommunicationBackend()
        let defaults = UserDefaults(suiteName: suite)!
        defaults.removePersistentDomain(forName: suite)
        service = CommunicationService(backend: backend, store: ContactsStore(defaults: defaults))
        service.store.setLabel("Bob", for: "c-bob")
        backend.contactsList = [ContactRecord(id: "c-bob")]
        groupsBackend = PollGroups()
        groupsBackend.entry = entry()
        groups = GroupsService(backend: groupsBackend, engine: nil, fileURL: nil)
        try await groups.refresh()
    }

    /// Группа с тремя участниками, я — рядовой участник.
    private func entry() -> GroupEntry {
        let chatGroup = ChatGroup(id: group, title: "Family", photoVersion: nil, myRole: .member, myMemberID: meMember,
                                  joinApproval: true, muted: false, memberCount: 3, createdAt: Date(timeIntervalSince1970: 1))
        let members = [
            GroupMember(memberID: meMember, role: .member, contactID: nil, me: true, avatarVersion: nil, devices: [1]),
            GroupMember(memberID: bobMember, role: .owner, contactID: "c-bob", me: false, avatarVersion: nil, devices: [1]),
            GroupMember(memberID: veraMember, role: .member, contactID: nil, me: false, avatarVersion: nil, devices: [1]),
        ]
        return GroupEntry(group: chatGroup, members: members)
    }

    /// Модель чата группы и её сервис сообщений.
    private func chat() -> (ContactChatViewModel, MessagesService, FakeMessagesBackend) {
        let messagesBackend = FakeMessagesBackend()
        let messages = MessagesService(backend: messagesBackend, store: MessagesStore(fileURL: nil))
        let model = ContactChatViewModel(contactID: chatKey, service: service, messages: messages, groups: groups)
        return (model, messages, messagesBackend)
    }

    /// Опрос из примеров: «Куда?» с тремя вариантами.
    private func poll(multi: Bool = false, anon: Bool = false) -> ChatPoll {
        ChatPoll(question: "Куда?", options: ["Море", "Горы", "Дача"], multi: multi, anon: anon)
    }

    /// Сообщение-опрос в хранилище: `outgoing` — мой, `ballots` — голоса участников, `closed` — автор закрыл.
    @discardableResult
    private func insertPoll(_ messages: MessagesService, id: String = "p1", outgoing: Bool = false,
                            sender: String? = nil, multi: Bool = false, anon: Bool = false, closed: Bool = false,
                            ballots: [String: [Int]] = [:]) -> ChatMessage {
        var value = poll(multi: multi, anon: anon)
        value.closed = closed
        // Голоса по времени и курсору сервера — порядок «последний голос участника».
        for (index, pair) in ballots.sorted(by: { $0.key < $1.key }).enumerated() {
            value.ballots[pair.key] = PollBallot(choices: pair.value, at: Date(timeIntervalSince1970: TimeInterval(100 + index)),
                                                 seq: 100 + index)
        }
        var message = ChatMessage(id: id, clientID: nil, contactID: chatKey, outgoing: outgoing,
                                  text: ChatPoll.textPrefix + value.question, createdAt: Date(timeIntervalSince1970: 10))
        message.poll = value
        message.senderMemberID = outgoing ? meMember : (sender ?? bobMember)
        message.senderName = outgoing ? nil : "Bob"
        messages.store.insert(message)
        return message
    }

    /// (а) Опрос уходит сообщением «📊 вопрос» с вариантами; лист создания закрывается.
    func testSendPollSendsQuestionAndOptions() async throws {
        let (model, messages, messagesBackend) = chat()
        await model.onAppear()
        model.openPollSheet()
        XCTAssertTrue(model.pollSheetShown, "в группе «Опрос» открывает лист создания")
        await model.sendPoll(question: " Куда? ", options: ["Море", " ", "Горы"], multi: true, anon: false)
        let sent = try XCTUnwrap(messagesBackend.sent.last, "опрос ушёл на сервер")
        XCTAssertEqual(sent.text, "📊 Куда?", "в списках чатов и поиске опрос — текстом")
        XCTAssertEqual(sent.poll?.options, ["Море", "Горы"], "пустые варианты в опрос не попадают")
        XCTAssertEqual(sent.poll?.multi, true)
        XCTAssertFalse(model.pollSheetShown, "лист создания закрыт")
        XCTAssertEqual(messages.store.messages(for: chatKey).last?.poll?.options, ["Море", "Горы"])
    }

    /// (б) Строка ленты опроса: карточка с процентами, текст пузыря не показывается.
    func testPollRowShowsPercent() async {
        let (model, messages, _) = chat()
        await model.onAppear()
        // Два голоса за первый вариант из трёх проголосовавших — 67 %, за второй — 33 %.
        insertPoll(messages, ballots: [bobMember: [0], veraMember: [0], meMember: [1]])
        let row = model.entries.compactMap { entry -> ChatMessageRow? in
            if case .message(let row) = entry { return row }
            return nil
        }.first { $0.id == "p1" }
        XCTAssertNotNil(row?.poll, "у сообщения-опроса есть карточка")
        XCTAssertEqual(row?.poll?.options.map(\.percent), [67, 33, 0])
        XCTAssertEqual(row?.poll?.options.map(\.count), [2, 1, 0])
        XCTAssertEqual(row?.poll?.votersCount, 3)
        XCTAssertEqual(row?.text, "", "вместо текста пузыря — карточка опроса")
        XCTAssertTrue(row?.poll?.showResults == true, "я проголосовал — итог виден")
        XCTAssertFalse(row?.canEdit == true, "опрос не правится")
        XCTAssertFalse(row?.canForward == true, "опрос не пересылается")
    }

    /// (в) Голос уходит тихим сервисным сообщением с выбранными номерами; итог берётся с сервера.
    func testVoteSendsChoices() async throws {
        let (model, messages, messagesBackend) = chat()
        await model.onAppear()
        insertPoll(messages)
        await model.votePoll(messageID: "p1", choices: [1])
        let sent = try XCTUnwrap(messagesBackend.sent.last, "голос ушёл на сервер")
        XCTAssertEqual(sent.choices, [1])
        XCTAssertEqual(sent.body["silent"] as? Bool, true, "голос — тихое сервисное сообщение, без пуша")
        XCTAssertEqual(messages.store.messages(for: chatKey).count, 1, "голос строки в ленте не даёт")
        XCTAssertEqual(messages.store.message(id: "p1", contactID: chatKey)?.poll?.choices(of: meMember), [1])
    }

    /// Несколько ответов и отзыв меняют итог в том же пузыре и оставляют черновик в поле сообщения.
    func testMultiVoteAndRetractionPreserveDraft() async throws {
        let (model, messages, backend) = chat()
        await model.onAppear()
        insertPoll(messages, multi: true)
        model.composerText = "До встречи"

        // Состояние карточки после ответа сервера.
        func card() throws -> ChatPollUi {
            let message = try XCTUnwrap(messages.store.message(id: "p1", contactID: chatKey))
            return try XCTUnwrap(ChatPollUi.card(of: message, myMemberID: meMember))
        }

        await model.votePoll(messageID: "p1", choices: [0, 2])
        let voted = try card()
        XCTAssertEqual(voted.options.map(\.mine), [true, false, true])
        XCTAssertEqual(voted.votersCount, 1)
        XCTAssertTrue(voted.showResults)

        await model.retractVote(messageID: "p1")
        let retracted = try card()
        XCTAssertEqual(retracted.options.map(\.mine), [false, false, false])
        XCTAssertEqual(retracted.votersCount, 0)
        XCTAssertFalse(retracted.showResults)
        XCTAssertEqual(backend.sent.map(\.choices), [[0, 2], []])
        XCTAssertTrue(backend.sent.allSatisfy { $0.pollID == "p1" && $0.silent })
        XCTAssertEqual(messages.store.messages(for: chatKey).count, 1)
        XCTAssertEqual(model.composerText, "До встречи")
    }

    /// (г) Закрытый опрос голосов не принимает; чужой опрос закрыть нельзя, свой — можно после вопроса.
    func testClosedAndForeignPollRights() async throws {
        let (model, messages, messagesBackend) = chat()
        await model.onAppear()
        insertPoll(messages, id: "foreign")
        insertPoll(messages, id: "mine", outgoing: true)
        insertPoll(messages, id: "closed", sender: bobMember, closed: true)
        let rows = Dictionary(uniqueKeysWithValues: model.entries.compactMap { entry -> (String, ChatMessageRow)? in
            if case .message(let row) = entry { return (row.id, row) }
            return nil
        }.map { ($0.0, $0.1) })
        XCTAssertEqual(rows["closed"]?.poll?.canVote, false, "в закрытом опросе голосовать нельзя")
        XCTAssertEqual(rows["closed"]?.poll?.canClose, false, "закрытый опрос закрывать нечего")
        XCTAssertEqual(rows["foreign"]?.poll?.canClose, false, "чужой опрос закрыть нельзя")
        XCTAssertEqual(rows["foreign"]?.poll?.canVote, true)
        XCTAssertEqual(rows["mine"]?.poll?.canClose, true, "свой открытый опрос автор закрывает")
        // Закрытие своего: сначала вопрос, потом тихое сервисное сообщение.
        model.askClosePoll(messageID: "mine")
        XCTAssertEqual(model.pollCloseID, "mine", "закрытие спрашивает подтверждение")
        await model.closePoll(messageID: "mine")
        let sent = try XCTUnwrap(messagesBackend.sent.last)
        XCTAssertNil(sent.choices, "закрытие — без вариантов")
        XCTAssertEqual(messages.store.message(id: "mine", contactID: chatKey)?.poll?.closed, true)
        XCTAssertNil(model.pollCloseID, "вопрос закрыт")
        // Голос в закрытый опрос не уходит вовсе.
        let before = messagesBackend.sent.count
        await model.votePoll(messageID: "closed", choices: [0])
        XCTAssertEqual(messagesBackend.sent.count, before, "закрытый опрос голос не принимает")
    }

    /// (д) В анонимном опросе список проголосовавших не открывается; в обычном — открывается с именами.
    func testAnonymousPollHasNoVotersList() async {
        let (model, messages, _) = chat()
        await model.onAppear()
        insertPoll(messages, id: "anon", anon: true, ballots: [bobMember: [0], meMember: [1]])
        insertPoll(messages, id: "open", ballots: [bobMember: [0], meMember: [1]])
        model.showVoters(messageID: "anon")
        XCTAssertNil(model.pollVoters, "в анонимном опросе имён проголосовавших нет")
        model.showVoters(messageID: "open")
        XCTAssertEqual(model.pollVoters?.question, "Куда?")
        XCTAssertEqual(model.pollVoters?.options.map(\.names), [["Bob"], [L10n.Chat.you], []],
                       "имена: метка моего контакта и «Ты»; за третий вариант никто не голосовал")
        model.closeVoters()
        XCTAssertNil(model.pollVoters)
    }
}

/// Сервер групп для тестов опросов: одна группа.
private final class PollGroups: GroupsBackend {
    /// Группа для `GET /v1/groups/{id}`; nil — меня в ней нет.
    var entry: GroupEntry?

    /// id моих групп.
    func list() async throws -> [String] { entry.map { [$0.group.id] } ?? [] }

    /// Группа с участниками или `group_not_found`.
    func get(_ id: String) async throws -> GroupEntry {
        guard let entry, entry.group.id == id else { throw GroupFailure.notFound }
        return entry
    }

    /// Прочие маршруты — пустой ответ.
    func call(_ method: String, _ path: String, _ body: [String: Any]?) async throws -> [String: Any] { [:] }
}
