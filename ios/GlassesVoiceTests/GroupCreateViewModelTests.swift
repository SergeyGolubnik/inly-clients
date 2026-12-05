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
                return ["group_id": Self.groupID, "title": "Семья", "member_count": 3, "join_approval": joinApproval,
                        "member": member]
            }
            return joinApproval ? ["group_id": Self.groupID]
                : ["group": ["id": Self.groupID, "my_member_id": "aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa", "title": "Семья"]]
        }
        return [:]
    }
}
