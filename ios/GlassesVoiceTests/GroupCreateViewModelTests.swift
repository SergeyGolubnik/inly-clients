//
//  GroupCreateViewModelTests.swift
//  Inly · Тесты · Группы
//
//  Что делает: листы групп (C-0051) без сети — «Создать» неактивна без названия, создание отдаёт id группы и
//  выбранные контакты, отказы (50 участников, заявка админу, неверная ссылка) дают свои тексты.
//  Зачем: поведение листов до сборки UI проверяется на фейке сервера, который отвечает словарями протокола.
//  Связи: GroupCreateViewModel, GroupJoinViewModel, GroupsService, GroupsBackend, GroupFailure; CommunicationViewModelTests.
//

import XCTest
@testable import GlassesVoice

/// Тесты листов групп.
@MainActor
final class GroupCreateViewModelTests: XCTestCase {
    /// Сервер групп.
    private var server: FakeGroupsServer!
    /// Группы.
    private var groups: GroupsService!
    /// «Общение».
    private var communication: CommunicationService!
    /// Модель листа создания.
    private var model: GroupCreateViewModel!
    /// id группы, отданный листом.
    private var created: String?
    /// id группы, чат которой просили открыть.
    private var opened: String?
    /// Имя набора настроек.
    private let suite = "GroupCreateViewModelTests"

    /// Свежие фейки.
    override func setUp() async throws {
        let backend = FakeCommunicationBackend()
        backend.contactsList = [ContactRecord(id: "c1"), ContactRecord(id: "c2"), ContactRecord(id: "c3", blocked: true),
                                ContactRecord(id: "c4", deleted: true)]
        let defaults = UserDefaults(suiteName: suite)!
        defaults.removePersistentDomain(forName: suite)
        communication = CommunicationService(backend: backend, store: ContactsStore(defaults: defaults))
        await communication.refresh()
        communication.store.setLabel("Анна", for: "c1")
        server = FakeGroupsServer()
        groups = GroupsService(backend: server, engine: nil, fileURL: nil, newID: { "client-1" })
        created = nil
        opened = nil
        model = GroupCreateViewModel(communication: communication, groups: groups) { [weak self] id in self?.created = id }
    }

    /// Шаг 1: только мои контакты, имена — как в списке чатов (метка или «Контакт Inly»).
    func testCandidatesWithoutBlockedAndDeleted() {
        XCTAssertEqual(model.candidates.map(\.id), ["c1", "c2"])
        XCTAssertEqual(model.candidates.map(\.name), ["Анна", L10n.Communication.contactUnnamed])
    }

    /// «Создать» неактивна, пока название пустое или длиннее 64 символов.
    func testCreateDisabledWithoutTitle() {
        XCTAssertFalse(model.canCreate, "empty title — nothing to create")
        model.title = "   "
        XCTAssertFalse(model.canCreate, "spaces only — still empty")
        model.title = String(repeating: "a", count: GroupCreateViewModel.titleLimit + 1)
        XCTAssertFalse(model.canCreate, "longer than 64 characters")
        model.title = "Семья"
        XCTAssertTrue(model.canCreate)
    }

    /// Создание: шаг 2, название без пробелов, выбранные контакты — на сервер, id группы — экрану «Общение».
    func testCreateSendsChosenContacts() async {
        model.next()
        XCTAssertEqual(model.stage, .name)
        model.title = " Семья "
        model.toggle("c2")
        model.toggle("c1")
        await model.create()
        XCTAssertEqual(server.lastTitle, "Семья")
        XCTAssertEqual(server.lastContacts, ["c1", "c2"], "contacts go in the list order")
        XCTAssertEqual(created, FakeGroupsServer.groupID)
        XCTAssertNil(model.failure)
    }

    /// «Создать» без выбранных контактов зовёт сервер с пустым составом (группа из одного меня).
    func testCreateWithoutContacts() async {
        model.next()
        model.title = "Семья"
        await model.create()
        XCTAssertEqual(server.lastContacts, [])
        XCTAssertEqual(created, FakeGroupsServer.groupID)
    }

    /// 50 участников — свой текст отказа, id группы не отдаётся.
    func testFullFailureHasOwnText() async {
        server.failure = .full
        model.next()
        model.title = "Семья"
        await model.create()
        XCTAssertEqual(model.failure, L10n.Groups.errorFull)
        XCTAssertNil(created)
    }

    /// Вступление с одобрением: превью с названием и участниками, «Вступить» — «заявка отправлена», чат не открыт.
    func testJoinPendingShowsRequestText() async {
        let join = GroupJoinViewModel(code: "7K2M9QXA", groups: groups) { [weak self] id in self?.opened = id }
        await join.load()
        XCTAssertEqual(join.title, "Семья")
        XCTAssertEqual(join.membersText, L10n.Groups.memberCount(3))
        XCTAssertFalse(join.isMember)
        await join.join()
        XCTAssertEqual(join.stage, .pending)
        XCTAssertEqual(join.title, "Семья")
        XCTAssertEqual(InlyAvatar.initials(of: join.title), "С")
        XCTAssertNil(opened, "a request waits for an admin — no chat yet")
    }

    /// Вступление без одобрения: вступил — открывается чат группы.
    func testJoinJoinedOpensChat() async {
        server.joinApproval = false
        let join = GroupJoinViewModel(code: "7K2M9QXA", groups: groups) { [weak self] id in self?.opened = id }
        await join.load()
        await join.join()
        XCTAssertEqual(opened, FakeGroupsServer.groupID)
    }

    /// Неверная ссылка — свой текст, вступить некуда.
    func testInviteInvalidHasOwnText() async {
        server.previewFailure = .inviteInvalid
        let join = GroupJoinViewModel(code: "00000000", groups: groups) { _ in }
        await join.load()
        XCTAssertEqual(join.stage, .failed(L10n.Groups.errorInviteInvalid))
    }

    /// Уже участник — «Открыть чат», без вступления.
    func testMemberOpensChat() async {
        server.member = true
        let join = GroupJoinViewModel(code: "7K2M9QXA", groups: groups) { [weak self] id in self?.opened = id }
        await join.load()
        XCTAssertTrue(join.isMember)
        join.openChat()
        XCTAssertEqual(opened, FakeGroupsServer.groupID)
        XCTAssertFalse(server.calls.contains("POST v1/groups/join/7K2M9QXA"))
    }

    /// Ссылка на канал с `subscriber_count`: точное число подписчиков, не общий `member_count`.
    func testChannelJoinUsesSubscriberCount() async {
        server.previewKind = "channel"
        server.previewMemberCount = 9
        server.previewSubscriberCount = 5
        let join = GroupJoinViewModel(code: "7K2M9QXA", groups: groups) { _ in }
        await join.load()
        XCTAssertEqual(join.membersText, ChannelViewModel.formatSubscribers(5))
        XCTAssertNotEqual(join.membersText, ChannelViewModel.formatSubscribers(9))
        XCTAssertNotEqual(join.membersText, L10n.Groups.memberCount(9))
    }

    /// Ссылка на канал без `subscriber_count`: общий `member_count` (авторы + подписчики) не показываем.
    func testChannelJoinWithoutSubscriberCountHasNoCount() async {
        server.previewKind = "channel"
        server.previewMemberCount = 9
        server.previewSubscriberCount = nil
        let join = GroupJoinViewModel(code: "7K2M9QXA", groups: groups) { _ in }
        await join.load()
        XCTAssertTrue(join.isChannel)
        XCTAssertNil(join.membersText, "member_count канала — авторы и подписчики, не выдаём его за подписчиков")
    }

    /// Разбор превью ссылки реальным сервисом: `kind: channel` — канал.
    func testInvitePreviewParsesChannelKind() async throws {
        server.previewKind = "channel"
        let preview = try await groups.invitePreview(code: "7K2M9QXA")
        XCTAssertEqual(preview.kind, .channel)
        XCTAssertEqual(preview.title, "Семья")
        XCTAssertEqual(preview.memberCount, 3)
    }

    /// Старый сервер без `kind` (и неизвестный вид) — группа, поведение не ломается.
    func testInvitePreviewDefaultsToGroupWithoutKind() async throws {
        let preview = try await groups.invitePreview(code: "7K2M9QXA")
        XCTAssertEqual(preview.kind, .group)
        XCTAssertNil(preview.subscriberCount)
        server.previewKind = "future"
        let unknown = try await groups.invitePreview(code: "7K2M9QXA")
        XCTAssertEqual(unknown.kind, .group)
    }

    /// Канал: `subscriber_count` разбирается отдельно; без поля — nil, а не сумма из `member_count`.
    func testInvitePreviewParsesOptionalSubscriberCount() async throws {
        server.previewKind = "channel"
        server.previewMemberCount = 9
        server.previewSubscriberCount = 5
        let preview = try await groups.invitePreview(code: "7K2M9QXA")
        XCTAssertEqual(preview.subscriberCount, 5)
        XCTAssertEqual(preview.memberCount, 9)

        server.previewSubscriberCount = nil
        let absent = try await groups.invitePreview(code: "7K2M9QXA")
        XCTAssertNil(absent.subscriberCount)
        XCTAssertEqual(absent.memberCount, 9)
    }

    /// Канал по ссылке: заголовок и кнопки канала, число — подписчиками.
    func testChannelJoinUsesChannelWords() async {
        server.previewKind = "channel"
        server.previewSubscriberCount = 3
        server.previewMemberCount = 7
        let join = GroupJoinViewModel(code: "7K2M9QXA", groups: groups) { _ in }
        await join.load()
        XCTAssertTrue(join.isChannel)
        XCTAssertEqual(join.sheetTitle, L10n.Channels.joinTitle)
        XCTAssertEqual(join.actionTitle, L10n.Channels.joinJoin)
        XCTAssertEqual(join.membersText, ChannelViewModel.formatSubscribers(3))
    }

    /// Уже подписан на канал — кнопка «Открыть канал».
    func testChannelMemberOpensChannel() async {
        server.previewKind = "channel"
        server.member = true
        let join = GroupJoinViewModel(code: "7K2M9QXA", groups: groups) { _ in }
        await join.load()
        XCTAssertTrue(join.isChannel)
        XCTAssertTrue(join.isMember)
        XCTAssertEqual(join.actionTitle, L10n.Channels.joinOpen)
    }

    /// Группа по ссылке: прежние слова и поведение.
    func testGroupJoinKeepsGroupWords() async {
        server.previewMemberCount = 3
        server.previewSubscriberCount = 99
        let join = GroupJoinViewModel(code: "7K2M9QXA", groups: groups) { _ in }
        await join.load()
        XCTAssertFalse(join.isChannel)
        XCTAssertEqual(join.sheetTitle, L10n.Groups.joinTitle)
        XCTAssertEqual(join.actionTitle, L10n.Groups.joinJoin)
        XCTAssertEqual(join.membersText, L10n.Groups.memberCount(3))
    }

    /// Уже в группе — по-прежнему «Открыть чат».
    func testGroupMemberStillOpensChat() async {
        server.member = true
        let join = GroupJoinViewModel(code: "7K2M9QXA", groups: groups) { _ in }
        await join.load()
        XCTAssertFalse(join.isChannel)
        XCTAssertEqual(join.actionTitle, L10n.Groups.joinOpen)
    }

    /// Склонение подписчиков на существующих формах `channels.subscriber.*`.
    func testChannelJoinPluralizesSubscribers() async {
        server.previewKind = "channel"
        for count in [1, 2, 3, 5, 11, 21, 22, 25] {
            server.previewSubscriberCount = count
            server.previewMemberCount = count + 2
            let join = GroupJoinViewModel(code: "7K2M9QXA", groups: groups) { _ in }
            await join.load()
            XCTAssertEqual(join.membersText, ChannelViewModel.formatSubscribers(count), "count \(count)")
        }
        XCTAssertEqual(String(format: Localizer.string("channels.subscriber.one", language: "ru"), 1), "1 подписчик")
        XCTAssertEqual(String(format: Localizer.string("channels.subscriber.few", language: "ru"), 2), "2 подписчика")
        XCTAssertEqual(String(format: Localizer.string("channels.subscriber.many", language: "ru"), 5), "5 подписчиков")
    }

    /// Канал: после заявки и отказа заголовок канала и канальные подписи сохраняются.
    func testChannelTitleSurvivesPendingAndFailed() async {
        server.previewKind = "channel"
        let pending = GroupJoinViewModel(code: "7K2M9QXA", groups: groups) { _ in }
        await pending.load()
        XCTAssertEqual(pending.title, "Семья")
        await pending.join()
        XCTAssertEqual(pending.stage, .pending)
        XCTAssertEqual(pending.title, "Семья")
        XCTAssertTrue(pending.isChannel)
        XCTAssertEqual(pending.sheetTitle, L10n.Channels.joinTitle)

        let failed = GroupJoinViewModel(code: "7K2M9QXA", groups: groups) { _ in }
        await failed.load()
        server.failure = .network
        await failed.join()
        if case .failed = failed.stage {} else { XCTFail("ожидался отказ вступления") }
        XCTAssertEqual(failed.title, "Семья")
        XCTAssertTrue(failed.isChannel)
        XCTAssertEqual(failed.sheetTitle, L10n.Channels.joinTitle)
    }

    /// Заголовок в шапке: пустое название канала даёт канальную подпись, группы — прежнюю.
    func testEmptyTitleFallbackKeepsChannelWords() async {
        server.previewKind = "channel"
        server.previewTitle = ""
        let channel = GroupJoinViewModel(code: "7K2M9QXA", groups: groups) { _ in }
        await channel.load()
        XCTAssertEqual(channel.title, L10n.Channels.joinTitle)
        XCTAssertEqual(channel.sheetTitle, L10n.Channels.joinTitle)

        server.previewKind = nil
        let group = GroupJoinViewModel(code: "7K2M9QXA", groups: groups) { _ in }
        await group.load()
        XCTAssertEqual(group.title, L10n.Groups.joinTitle)
        XCTAssertEqual(group.sheetTitle, L10n.Groups.joinTitle)
    }
}

/// Фейк сервера групп: одна группа для списка и словари протокола на остальные маршруты.
@MainActor
final class FakeGroupsServer: GroupsBackend {
    /// id группы теста.
    static let groupID = "11111111-1111-1111-1111-111111111111"
    /// Группа для `GET /v1/groups` и `GET /v1/groups/{id}`; nil — групп нет.
    var entry: GroupEntry?
    /// Название последней созданной группы.
    private(set) var lastTitle: String?
    /// Контакты последней созданной группы.
    private(set) var lastContacts: [String] = []
    /// Вызовы по порядку.
    private(set) var calls: [String] = []
    /// Отказ любого маршрута.
    var failure: GroupFailure?
    /// Отказ превью ссылки.
    var previewFailure: GroupFailure?
    /// Вступление — с одобрением (заявка) или сразу.
    var joinApproval = true
    /// Я уже участник группы из ссылки.
    var member = false
    /// `kind` в превью ссылки (`nil` — сервер старой сборки, поля нет).
    var previewKind: String?
    /// Название в превью ссылки.
    var previewTitle = "Семья"
    /// `member_count` в превью ссылки.
    var previewMemberCount = 3
    /// `subscriber_count` в превью ссылки (`nil` — поля нет).
    var previewSubscriberCount: Int?

    /// id моих групп.
    func list() async throws -> [String] { entry.map { [$0.group.id] } ?? [] }

    /// Группа с участниками.
    func get(_ id: String) async throws -> GroupEntry {
        guard let entry, entry.group.id == id else { throw GroupFailure.notFound }
        return entry
    }

    /// Словари протокола: создание группы, превью и вступление по ссылке.
    func call(_ method: String, _ path: String, _ body: [String: Any]?) async throws -> [String: Any] {
        calls.append("\(method) \(path)")
        if let failure { throw failure }
        if path == "v1/groups" {
            lastTitle = body?["title"] as? String
            lastContacts = body?["member_contact_ids"] as? [String] ?? []
            return ["group": ["id": Self.groupID, "my_member_id": "aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa",
                              "title": lastTitle ?? "", "member_count": lastContacts.count + 1]]
        }
        if path.hasPrefix("v1/groups/join/") {
            if let previewFailure, method == "GET" { throw previewFailure }
            if method == "GET" {
                var preview: [String: Any] = ["group_id": Self.groupID, "title": previewTitle, "member_count": previewMemberCount,
                                              "join_approval": joinApproval, "member": member]
                if let previewKind { preview["kind"] = previewKind }
                if let previewSubscriberCount { preview["subscriber_count"] = previewSubscriberCount }
                return preview
            }
            return joinApproval ? ["group_id": Self.groupID]
                : ["group": ["id": Self.groupID, "my_member_id": "aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa", "title": "Семья"]]
        }
        return [:]
    }
}
