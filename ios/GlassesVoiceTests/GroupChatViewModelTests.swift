//
//  GroupChatViewModelTests.swift
//  Inly · Тесты экрана контакта
//
//  Что делает: чат группы (ключ `g:<id>`, C-0051 Ф5в) без сети — в шапке название и «N участников», звонков 1:1 нет;
//  звонки группы (C-0071) — кнопки в шапке, плашка «Идёт звонок · N · Войти» по кадрам и строки журнала в ленте
//  («Звонок в группе» / «Пропущенный звонок в группе»);
//  имя отправителя над входящими (метка контакта, его имя из содержимого, «Участник») и только у первого подряд;
//  «Удалить у всех» чужого — только владельцу и админам; «Пожаловаться» зовёт `POST v1/groups/<id>/reports` с причиной;
//  меня удалили — композера нет, подпись «Вы больше не участник», история остаётся.
//  Упоминания (C-0052): подсказки «@» в группе (кроме меня, имя контакта), выбор вставляет «@Имя », отправка несёт
//  смещения в UTF-16, входящее с упоминанием меня помечается `mentionsMe`.
//  Зачем: правила группы — в модели, а не во вью (ADR-0009); поведение — как GroupChatViewModelTest.kt на Android.
//  Связи: ContactChatViewModel(+Messages), GroupsService, GroupCallRinger (фейк сервера звонков — GroupCallTests),
//  ChatTimelineBuilder, ChatMessageRow; фейки ниже.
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
    /// id звонка группы теста.
    private let callID = "55555555-5555-5555-5555-555555555555"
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

    /// Ринг групповых звонков без LiveKit и CallKit: сервер — фейк `GroupCallTests.FakeBackend`, системного звонка нет.
    private func ringer(_ fake: GroupCallTests.FakeBackend? = nil) -> GroupCallRinger {
        let callsBackend = fake ?? GroupCallTests.FakeBackend()
        return GroupCallRinger(manager: GroupCallManager(backend: callsBackend, keys: GroupCallKeyChannel()),
                               backend: callsBackend, callKit: { nil })
    }

    /// Строки сообщений ленты.
    private func rows(_ model: ContactChatViewModel) -> [ChatMessageRow] {
        model.entries.compactMap { entry -> ChatMessageRow? in
            if case .message(let row) = entry { return row }
            return nil
        }
    }

    /// В группе нет звонков 1:1: кнопок «Позвонить» нет, а журнал группового звонка стоит в ленте как «Звонок в группе»
    /// (C-0071: групповые звонки пишутся в тот же журнал, ключ чата `g:<id>`).
    func testGroupHeaderHasNoDirectCalls() async {
        let started = Date(timeIntervalSince1970: 1_760_500_100)
        service.record(RecentCall(id: "call", outgoing: true, viaLink: false, contactID: GroupChat.key(group),
                                  createdAt: started, answeredAt: started, endedAt: started.addingTimeInterval(42)))
        let (model, _) = chat()
        await model.onAppear()
        XCTAssertTrue(model.isGroup)
        XCTAssertEqual(model.name, "Family")
        XCTAssertEqual(model.initials, InlyAvatar.initials(of: "Family"), "initials come from the group title")
        XCTAssertEqual(model.subtitle, L10n.Groups.memberCount(3))
        XCTAssertFalse(model.canCall, "1:1 call buttons stay off in a group")
        XCTAssertFalse(model.canVideoCall)
        XCTAssertTrue(model.canWrite)
        let items = model.entries.compactMap { entry -> ChatTimelineItem? in
            if case .call(let item) = entry { return item }
            return nil
        }
        XCTAssertEqual(items.map(\.id), ["call"], "the group call journal reaches the group timeline")
        XCTAssertEqual(items.first?.title, L10n.GroupCall.chatCall)
        XCTAssertEqual(items.first?.detail,
                       L10n.Communication.recentDetail(started.shortStamp(), RecentCallRowModel.duration(42)))
    }

    /// Кнопки звонка в группе — только у группы и только с рингом: без него (тесты, превью) их нет, личному чату они не нужны.
    func testGroupCallButtonsNeedGroupAndRinger() async {
        let (withoutRinger, _) = chat()
        await withoutRinger.onAppear()
        XCTAssertFalse(withoutRinger.canGroupCall, "a build without group calls shows no buttons")

        let (model, _) = chat()
        model.groupCalls = ringer()
        await model.onAppear()
        XCTAssertTrue(model.canGroupCall)

        // Личный чат: кнопки группового звонка ему не принадлежат, даже если ринг есть.
        let personal = ContactChatViewModel(contactID: "c-bob", service: service)
        personal.groupCalls = ringer()
        XCTAssertFalse(personal.canGroupCall)
    }

    /// Плашка «Идёт звонок · N · Войти»: есть по кадру `group_call` с составом, пропадает по `group_call_ended`;
    /// у личного чата плашки не бывает.
    func testGroupCallBannerFollowsActiveCall() async {
        let (model, _) = chat()
        let calls = ringer()
        model.groupCalls = calls
        await model.onAppear()
        XCTAssertNil(model.groupCallBanner, "no call — no banner")

        calls.manager.onCall(GroupCallInfo(id: callID, groupID: group, startedBy: bobMember,
                                           startedAt: Date(timeIntervalSince1970: 1_760_500_000),
                                           participants: [bobMember, veraMember]))
        XCTAssertEqual(model.groupCallBanner, GroupCallBanner(callID: callID, count: 2, video: false))

        calls.manager.onEnded(groupID: group, callID: callID)
        XCTAssertNil(model.groupCallBanner, "the call is over — the banner goes away")

        // Видеозвонок с одним участником: сколько в комнате и видео ли это.
        calls.manager.onCall(GroupCallInfo(id: callID, groupID: group, video: true, startedBy: bobMember,
                                           participants: [bobMember]))
        XCTAssertEqual(model.groupCallBanner, GroupCallBanner(callID: callID, count: 1, video: true))

        // Личный чат: плашки нет даже при идущем звонке группы.
        let personal = ContactChatViewModel(contactID: "c-bob", service: service)
        personal.groupCalls = calls
        XCTAssertNil(personal.groupCallBanner)
    }

    /// Исключение из открытой группы: кадра конца нет, опоздавшие состав и ответ сервера не возвращают «Войти».
    func testRemovedMemberCannotJoinStaleCall() async {
        let (model, _) = chat()
        let callsBackend = GroupCallTests.FakeBackend()
        let calls = ringer(callsBackend)
        model.groupCalls = calls
        await model.onAppear()
        calls.manager.onCall(GroupCallInfo(id: callID, groupID: group, participants: [bobMember]))
        XCTAssertEqual(model.groupCallBanner?.callID, callID)

        groupsBackend.entry = nil
        try? await groups.refresh(group)
        XCTAssertFalse(model.canGroupCall)
        XCTAssertNil(model.groupCallBanner)
        calls.manager.onCall(GroupCallInfo(id: callID, groupID: group, participants: [bobMember, veraMember]))
        XCTAssertNil(model.groupCallBanner)
        callsBackend.current = GroupCallInfo(id: callID, groupID: group, participants: [veraMember])
        await calls.manager.refreshActive(groupID: group)
        XCTAssertNil(model.groupCallBanner)
        model.joinGroupCall()
        await model.onAppear()
        XCTAssertNil(model.groupCallBanner)
        XCTAssertTrue(callsBackend.calls.isEmpty)
    }

    /// Исключение, заявка и одобрение без переоткрытия чата и без нового кадра звонка.
    func testReadmissionRefreshesOnlyOpenChatAndDoesNotJoin() async throws {
        let (model, messages) = chat()
        let backend = GroupCallTests.FakeBackend()
        let calls = ringer(backend)
        messages.groups = groups
        AppContainer.wireGroupCalls(calls.manager, messages: messages)
        model.groupCalls = calls
        await model.onAppear()
        let old = GroupCallInfo(id: callID, groupID: group, participants: [bobMember])
        calls.manager.onCall(old)
        groupsBackend.entry = nil
        try await groups.refresh()
        XCTAssertNil(calls.manager.active[group])
        calls.manager.onCall(old)
        model.joinGroupCall()
        XCTAssertNil(model.groupCallBanner)
        XCTAssertFalse(model.canGroupCall)
        let read = expectation(description: "active room after approval")
        backend.current = GroupCallInfo(id: callID, groupID: group, participants: [bobMember, veraMember])
        backend.beforeReply = { read.fulfill() }
        groupsBackend.entry = entry(role: .member)
        try await groups.refresh(group)
        XCTAssertTrue(model.canGroupCall)
        XCTAssertNil(model.groupCallBanner, "the old roster cannot stand in for the new reply")
        await fulfillment(of: [read], timeout: 2)
        XCTAssertEqual(model.groupCallBanner, GroupCallBanner(callID: callID, count: 2, video: false))
        XCTAssertTrue(backend.calls.isEmpty, "approval does not join the room")
        calls.manager.onEnded(groupID: group, callID: callID)
        XCTAssertNil(model.groupCallBanner)
        model.onDisappear()
        groupsBackend.entry = nil
        try await groups.refresh()
        groupsBackend.entry = entry(role: .member)
        try await groups.refresh(group)
        await Task.yield()
        XCTAssertNil(calls.manager.active[group])
    }

    /// Успешный список, обрыв при получении состава и затем подтверждённое исключение.
    func testPartialDirectoryFailureKeepsKnownCallUntilDenial() async throws {
        let (model, messages) = chat()
        let calls = ringer(GroupCallTests.FakeBackend())
        messages.groups = groups
        AppContainer.wireGroupCalls(calls.manager, messages: messages)
        model.groupCalls = calls
        groupsBackend.entry = entry(role: .member)
        try await groups.refresh()
        calls.manager.onCall(GroupCallInfo(id: callID, groupID: group, participants: [bobMember]))
        groupsBackend.detailFailure = .network
        try await groups.refresh()
        XCTAssertEqual(model.groupCallBanner?.callID, callID)
        groupsBackend.detailFailure = .notFound
        try await groups.refresh()
        XCTAssertFalse(model.canGroupCall)
        XCTAssertNil(calls.manager.active[group])
    }

    /// Отменённая загрузка группы не помечает её открытой поверх нового диалога.
    func testCancelledAppearanceDoesNotReplaceNextChat() async {
        let (model, messages) = chat()
        groupsBackend.entry = entry(role: .member)
        groupsBackend.beforeReply = {
            messages.openChatID = "next"
            withUnsafeCurrentTask { $0?.cancel() }
        }
        let appearance = Task { await model.onAppear() }
        await appearance.value
        XCTAssertEqual(messages.openChatID, "next")
    }

    /// Исключение опережает старые ответы комнаты, группы и списка групп.
    func testRemovalInvalidatesDelayedRoomAndGroupSnapshots() async throws {
        let (model, messages) = chat()
        let backend = GroupCallTests.FakeBackend()
        let calls = ringer(backend)
        messages.groups = groups
        AppContainer.wireGroupCalls(calls.manager, messages: messages)
        model.groupCalls = calls
        await model.onAppear()
        backend.current = GroupCallInfo(id: callID, groupID: group, participants: [bobMember])
        backend.waitForReply = { [unowned self] in
            groupsBackend.entry = nil
            try? await groups.refresh(group)
        }
        await calls.manager.refreshActive(groupID: group)
        XCTAssertNil(calls.manager.active[group])
        XCTAssertFalse(model.canGroupCall)
        for fullList in [false, true] {
            groupsBackend.entry = entry(role: .member)
            groupsBackend.beforeReply = { [unowned self] in
                groupsBackend.entry = nil
                try? await groups.refresh(group)
            }
            if fullList { try await groups.refresh() } else { try await groups.refresh(group) }
            XCTAssertFalse(model.canGroupCall)
            XCTAssertNil(model.groupCallBanner)
        }
    }

    /// После удаления группы кэш комнаты уже не должен скрывать состоявшийся разговор из истории.
    func testDeletedGroupRestoresCallHistoryWithoutEndFrame() async throws {
        let (model, _) = chat()
        let calls = ringer()
        model.groupCalls = calls
        await model.onAppear()
        calls.manager.onCall(GroupCallInfo(id: callID, groupID: group, participants: [bobMember, meMember]))
        let start = Date(timeIntervalSince1970: 1_760_500_200)
        service.record(RecentCall(id: callID, outgoing: false, viaLink: false, contactID: GroupChat.key(group),
                                  createdAt: start, answeredAt: start, endedAt: start.addingTimeInterval(61)))
        XCTAssertTrue(callRows(model).isEmpty)

        try await groups.delete(group)
        XCTAssertNil(model.groupCallBanner)
        XCTAssertEqual(callRows(model).map(\.id), [callID])
    }

    /// Строки журнала группы: «Звонок в группе», если я был в нём, и «Пропущенный звонок в группе», если не вошёл.
    func testGroupCallRowsShowAttendedAndMissed() async {
        let start = Date(timeIntervalSince1970: 1_760_500_200)
        service.record(RecentCall(id: "joined", outgoing: true, viaLink: false, contactID: GroupChat.key(group),
                                  createdAt: start, answeredAt: start, endedAt: start.addingTimeInterval(61)))
        service.record(RecentCall(id: "missed", outgoing: false, viaLink: false, contactID: GroupChat.key(group),
                                  createdAt: start.addingTimeInterval(600), endedAt: start.addingTimeInterval(645),
                                  endReason: .ringTimeout))
        // Ещё идёт (нет `endedAt`): не «Пропущенный», его показывает плашка (C-0076).
        service.record(RecentCall(id: "ongoing", outgoing: false, viaLink: false, contactID: GroupChat.key(group),
                                  createdAt: start.addingTimeInterval(900)))
        let (model, _) = chat()
        await model.onAppear()
        let titles = model.entries.compactMap { entry -> String? in
            if case .call(let item) = entry { return "\(item.id)=\(item.title)" } else { return nil }
        }
        XCTAssertEqual(titles, ["joined=\(L10n.GroupCall.chatCall)", "missed=\(L10n.GroupCall.chatMissed)"])
    }

    /// Тайм-аут CallKit не закрывает комнату. После её закрытия пропущенный снова виден.
    func testTimeoutWhileRoomActiveHidesOnlyThisCall() async {
        let (model, _) = chat()
        let calls = ringer()
        model.groupCalls = calls
        await model.onAppear()
        let start = Date(timeIntervalSince1970: 1_760_500_200)
        let ended = start.addingTimeInterval(45)
        service.record(RecentCall(id: "earlier", outgoing: false, viaLink: false, contactID: GroupChat.key(group),
                                  createdAt: start.addingTimeInterval(-60), endedAt: start, endReason: .ringTimeout))
        calls.manager.onCall(GroupCallInfo(id: callID, groupID: group, participants: [bobMember]))
        service.record(RecentCall(id: callID, outgoing: false, viaLink: false, contactID: GroupChat.key(group),
                                  createdAt: start, endedAt: ended, endReason: .ringTimeout))
        XCTAssertEqual(model.groupCallBanner?.callID, callID)
        XCTAssertEqual(callRows(model).map(\.id), ["earlier"])
        calls.manager.onEnded(groupID: group, callID: callID)
        XCTAssertEqual(callRows(model).map(\.id), ["earlier", callID])
        XCTAssertEqual(callRows(model).last?.title, L10n.GroupCall.chatMissed)
    }

    /// Поздний вход: даже после повторной загрузки остаётся один состоявшийся звонок с длительностью.
    func testJoinedAfterTimeoutReplacesMissedCall() async {
        let (model, _) = chat()
        let calls = ringer()
        model.groupCalls = calls
        await model.onAppear()
        let start = Date(timeIntervalSince1970: 1_760_500_200)
        let missed = RecentCall(id: callID, outgoing: false, viaLink: false, contactID: GroupChat.key(group),
                                createdAt: start, endedAt: start.addingTimeInterval(45), endReason: .ringTimeout)
        let joined = start.addingTimeInterval(55)
        let attended = RecentCall(id: callID, outgoing: false, viaLink: false, contactID: GroupChat.key(group),
                                  createdAt: joined, answeredAt: joined, endedAt: joined.addingTimeInterval(61))
        calls.manager.onCall(GroupCallInfo(id: callID, groupID: group, participants: [bobMember]))
        service.record(missed)
        service.record(attended)
        service.record(missed)
        XCTAssertTrue(callRows(model).isEmpty)
        calls.manager.onEnded(groupID: group, callID: callID)
        XCTAssertEqual(callRows(model).map(\.title), [L10n.GroupCall.chatCall])
        XCTAssertEqual(ContactsStore(defaults: UserDefaults(suiteName: suite)!).callJournal, [attended])
    }

    /// Звонки из ленты группы.
    private func callRows(_ model: ContactChatViewModel) -> [ChatTimelineItem] {
        model.entries.compactMap { entry in
            if case .call(let item) = entry { return item }
            return nil
        }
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

    /// После ухода из группы или в канале открытое меню не может отправить быструю фразу.
    func testArrivalRequiresActiveOrdinaryGroup() async throws {
        let (model, messages) = chat()
        defer { messages.cleaner.stop() }
        await model.onAppear()
        let phrase = try XCTUnwrap(model.arrivalPhrases.first)
        groupsBackend.entry?.group.kind = .channel
        try await groups.refresh(group)
        XCTAssertTrue(model.arrivalPhrases.isEmpty)
        await model.sendArrival(phrase)
        groupsBackend.entry = nil
        _ = try? await groups.refresh(group)
        XCTAssertTrue(model.arrivalPhrases.isEmpty)
        await model.sendArrival(phrase)
        XCTAssertTrue(messagesBackend.sent.isEmpty)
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
    /// Однократное изменение состава после чтения, до получения ответа.
    var beforeReply: (() async -> Void)?
    /// Список доступен, но чтение состава не удалось.
    var detailFailure: GroupFailure?
    /// Жалобы: путь и тело запроса.
    private(set) var reports: [(path: String, body: [String: Any]?)] = []

    /// id моих групп.
    func list() async throws -> [String] { entry.map { [$0.group.id] } ?? [] }

    /// Группа с участниками или `group_not_found`.
    func get(_ id: String) async throws -> GroupEntry {
        if let detailFailure { throw detailFailure }
        guard let entry, entry.group.id == id else { throw GroupFailure.notFound }
        let action = beforeReply
        beforeReply = nil
        await action?()
        return entry
    }

    /// Жалоба запоминается; прочие маршруты — пустой ответ.
    func call(_ method: String, _ path: String, _ body: [String: Any]?) async throws -> [String: Any] {
        if method == "POST", path.hasSuffix("/reports") { reports.append((path, body)) }
        return [:]
    }
}
