//
//  GroupInfoViewModelTests.swift
//  Inly · Тесты · Группы
//
//  Что делает: «Инфо о группе» (C-0051) без сети — действия по ролям (участник не видит меню админа, владелец видит
//  «Передать владение»), выход владельца без передачи владения даёт свой текст, разбор жалобы «Удалить сообщение»
//  зовёт сервер с `delete`, выход закрывает лист и зовёт `onLeft`, имена — метки контактов.
//  Зачем: поведение листа проверяется на фейке сервера групп, который отвечает словарями протокола.
//  Связи: GroupInfoViewModel, GroupsService, GroupsBackend, GroupFailure, CommunicationService.
//

import XCTest
@testable import GlassesVoice

/// Тесты листа «Инфо о группе».
@MainActor
final class GroupInfoViewModelTests: XCTestCase {
    /// Сервер групп.
    private var server: FakeInfoGroups!
    /// Группы.
    private var groups: GroupsService!
    /// «Общение» (метки контактов).
    private var communication: CommunicationService!
    /// Модель листа.
    private var model: GroupInfoViewModel!
    /// Лист закрывали — выходили или группу удалили.
    private var left = false
    /// Имя набора настроек.
    private let suite = "GroupInfoViewModelTests"

    /// Свежие фейки: группа «Семья» с владельцем, админом и участником.
    override func setUp() async throws {
        let backend = FakeCommunicationBackend()
        backend.contactsList = [ContactRecord(id: "c1"), ContactRecord(id: "c2")]
        let defaults = UserDefaults(suiteName: suite)!
        defaults.removePersistentDomain(forName: suite)
        communication = CommunicationService(backend: backend, store: ContactsStore(defaults: defaults))
        await communication.refresh()
        communication.store.setLabel("Анна", for: "c1")
        server = FakeInfoGroups()
        groups = GroupsService(backend: server, engine: nil, fileURL: nil, newID: { "client-1" })
        left = false
        model = GroupInfoViewModel(groupID: FakeInfoGroups.groupID, groups: groups, communication: communication) {
            [weak self] in self?.left = true
        }
    }

    /// Участник без прав не видит действий админа: меню пустое, заявки и жалобы не спрашиваются.
    func testMemberWithoutRightsSeesNoAdminActions() async {
        server.entry = FakeInfoGroups.makeEntry(role: .member)
        await model.load()
        XCTAssertFalse(model.canManage)
        XCTAssertTrue(model.memberRows.allSatisfy { !$0.hasActions }, "member sees no admin menus")
        XCTAssertTrue(model.requestRows.isEmpty)
        XCTAssertTrue(model.reportRows.isEmpty)
        XCTAssertFalse(server.calls.contains { $0.contains("/requests") }, "no admin routes for a member")
    }

    /// Заявка не меняет ни состав, ни роль. Список обновляется прямо в открытом листе.
    func testNewRequestWhileGroupIsUnchangedAndLossOfRights() async throws {
        server.entry = FakeInfoGroups.makeEntry(role: .owner)
        await model.load()
        XCTAssertTrue(model.requestRows.isEmpty)
        let refreshed = expectation(description: "same roster, new request")
        server.requests = [["id": "request", "contact_id": "c1"]]
        server.onRequests = { refreshed.fulfill() }
        try await groups.refresh(FakeInfoGroups.groupID)
        await fulfillment(of: [refreshed], timeout: 2)
        XCTAssertEqual(model.requestRows, [.init(id: "request", name: "Анна")])
        server.entry = FakeInfoGroups.makeEntry(role: .member)
        try await groups.refresh(FakeInfoGroups.groupID)
        XCTAssertTrue(model.requestRows.isEmpty)
        XCTAssertTrue(model.reportRows.isEmpty)
        let count = server.calls.count
        await model.decide("request", approve: true)
        await model.resolve("report", action: "dismiss")
        model.stopObserving()
        server.entry = FakeInfoGroups.makeEntry(role: .admin)
        try await groups.refresh(FakeInfoGroups.groupID)
        await Task.yield()
        XCTAssertEqual(server.calls.count, count)
    }

    /// Утрата прав между GET и его ответом: не показывать старый список и не читать жалобы.
    func testLateRequestReplyAfterDemotion() async {
        server.entry = FakeInfoGroups.makeEntry(role: .admin)
        server.requests = [["id": "request"]]
        server.onRequests = { [unowned self] in
            server.entry = FakeInfoGroups.makeEntry(role: .member)
            try? await groups.refresh(FakeInfoGroups.groupID)
        }
        await model.load()
        XCTAssertFalse(model.canManage)
        XCTAssertTrue(model.requestRows.isEmpty)
        XCTAssertFalse(server.calls.contains { $0.hasSuffix("/reports") })
    }

    /// Владелец видит «Передать владение» у другого участника и «Снять админа» у админа.
    func testOwnerSeesTransferOwnership() async {
        server.entry = FakeInfoGroups.makeEntry(role: .owner)
        await model.load()
        XCTAssertTrue(model.canManage)
        // Строки: я, админ и участник.
        let admin = model.memberRows.first { $0.id == FakeInfoGroups.adminMemberID }
        XCTAssertEqual(admin?.actions, [.dismissAdmin, .transfer, .remove])
        let member = model.memberRows.first { $0.id == FakeInfoGroups.plainMemberID }
        XCTAssertEqual(member?.actions, [.makeAdmin, .transfer, .remove])
        XCTAssertEqual(model.memberRows.first { $0.isMe }?.actions.count, 0, "nothing to do with myself")
    }

    /// Владелец выходит без передачи владения — сервер отвечает `owner_must_transfer`, лист показывает свой текст.
    func testOwnerLeaveWithoutTransferShowsText() async {
        server.entry = FakeInfoGroups.makeEntry(role: .owner)
        server.leaveFailure = .ownerMustTransfer
        await model.load()
        await model.leave()
        XCTAssertEqual(model.errorText, L10n.Groups.errorOwnerMustTransfer)
        XCTAssertFalse(model.isFinished)
        XCTAssertFalse(left, "still a member — the tab is not told")
    }

    /// Жалоба «Удалить сообщение» разбирается на сервере с `action: delete`.
    func testReportDeleteCallsResolveWithDelete() async {
        server.entry = FakeInfoGroups.makeEntry(role: .owner)
        server.reports = [["id": "eeeeeeee-eeee-eeee-eeee-eeeeeeeeeeee",
                           "message_id": "ffffffff-ffff-ffff-ffff-ffffffffffff",
                           "sender_member_id": FakeInfoGroups.plainMemberID,
                           "reporter_member_id": FakeInfoGroups.adminMemberID, "reason": "spam"]]
        await model.load()
        // Текст не расшифровался — своя подпись.
        XCTAssertEqual(model.reportRows.first?.text, L10n.Groups.reportUnreadable)
        XCTAssertEqual(model.reportRows.first?.reason, L10n.Groups.reasonSpam)
        await model.resolve("eeeeeeee-eeee-eeee-eeee-eeeeeeeeeeee", action: "delete")
        XCTAssertEqual(server.resolveActions, ["delete"])
        XCTAssertTrue(server.calls.contains("POST v1/groups/\(FakeInfoGroups.groupID)/reports/eeeeeeee-eeee-eeee-eeee-eeeeeeeeeeee"))
    }

    /// Выход: группа уходит из списка, лист закрывается и вкладка получает `onLeft`.
    func testLeaveCallsOnLeft() async {
        server.entry = FakeInfoGroups.makeEntry(role: .member)
        await model.load()
        await model.leave()
        XCTAssertTrue(model.isFinished)
        XCTAssertTrue(left)
        XCTAssertNil(model.entry, "the group is gone from my list")
        XCTAssertNil(model.errorText)
    }

    /// Имена участников — метки контактов, «Вы» для себя и «Участник» без контакта.
    func testMemberNamesFollowLabels() async {
        server.entry = FakeInfoGroups.makeEntry(role: .owner)
        await model.load()
        XCTAssertEqual(model.memberRows.map(\.name), [L10n.Groups.memberMe, "Анна", L10n.Groups.memberUnknown])
        XCTAssertEqual(model.memberRows.first { $0.isMe }?.roleText, L10n.Groups.roleOwner)
        XCTAssertNil(model.memberRows.first { $0.id == FakeInfoGroups.plainMemberID }?.roleText, "a member has no role line")
    }

    /// «Без звука» уходит на сервер и возвращается в группу.
    func testMuteIsSentToServer() async {
        server.entry = FakeInfoGroups.makeEntry(role: .member)
        await model.load()
        await model.setMuted(true)
        XCTAssertTrue(server.calls.contains("PATCH v1/groups/\(FakeInfoGroups.groupID)"))
        XCTAssertTrue(model.isMuted)
    }

    /// Таймер исчезающих (C-0068): владелец меняет его полем группы `disappear_s`; участнику без прав менять нечего.
    func testPickDisappearTimerPatchesGroup() async {
        server.entry = FakeInfoGroups.makeEntry(role: .owner)
        await model.load()
        XCTAssertEqual(model.disappearTimer, 0)
        await model.pickDisappear(DisappearTimer.day)
        XCTAssertTrue(server.calls.contains("PATCH v1/groups/\(FakeInfoGroups.groupID)"), "таймер — поле группы")
        XCTAssertEqual(server.patches.last?["disappear_s"] as? Int, DisappearTimer.day)
        XCTAssertEqual(model.disappearTimer, DisappearTimer.day)
        // Тот же срок — новой отправки нет.
        let sent = server.patches.count
        await model.pickDisappear(DisappearTimer.day)
        XCTAssertEqual(server.patches.count, sent, "тот же таймер — не шлётся")
        // Участник без прав: менять нельзя.
        server.entry = FakeInfoGroups.makeEntry(role: .member)
        await model.load()
        await model.pickDisappear(DisappearTimer.week)
        XCTAssertEqual(server.patches.count, sent, "участник без прав таймер не меняет")
    }

    /// Активная ссылка с сервера видна при повторном входе («Поделиться» и «Отозвать»); после отзыва — нет (C-0051).
    func testServerInviteShowsRevoke() async {
        var entry = FakeInfoGroups.makeEntry(role: .owner)
        entry.group.inviteURL = "https://inly.chat/g/SERVER01"
        server.entry = entry
        await model.load()
        XCTAssertEqual(model.inviteURL?.absoluteString, "https://inly.chat/g/SERVER01")
        await model.revokeInvite()
        XCTAssertNil(model.inviteURL, "revoked link is hidden even if the cached group still has it")
    }

    /// Переименование: пустое и слишком длинное название не отправляются.
    func testRenameNeedsTitle() async {
        server.entry = FakeInfoGroups.makeEntry(role: .owner)
        await model.load()
        model.beginRename()
        XCTAssertEqual(model.renameTitle, "Семья")
        model.renameTitle = "   "
        XCTAssertFalse(model.canRename)
        await model.rename()
        XCTAssertFalse(server.calls.contains("PATCH v1/groups/\(FakeInfoGroups.groupID)"), "nothing to rename")
    }

    /// Канал: «N подписчиков», роль подписчика и подпись без контакта — канальные строки.
    func testChannelSubscriberWords() async {
        server.entry = FakeInfoGroups.makeChannelEntry(role: .subscriber)
        await model.load()
        XCTAssertTrue(model.isChannel)
        XCTAssertEqual(model.infoTitle, L10n.Channels.infoTitle)
        XCTAssertEqual(model.countText, ChannelViewModel.formatSubscribers(3))
        XCTAssertEqual(model.membersTitle, L10n.Channels.infoSubscribers)
        XCTAssertEqual(model.leaveTitle, L10n.Channels.actionLeave)
        XCTAssertEqual(model.deleteTitle, L10n.Channels.actionDelete)
        XCTAssertFalse(model.showsDisappear)
        XCTAssertEqual(model.keyNoteText, L10n.Channels.infoKeyNote)
        let other = model.memberRows.first { $0.id == FakeInfoGroups.plainMemberID }
        XCTAssertEqual(other?.roleText, L10n.Channels.roleSubscriber)
        XCTAssertEqual(other?.name, L10n.Channels.memberUnknown)
        XCTAssertEqual(model.memberRows.first { $0.id == FakeInfoGroups.adminMemberID }?.roleText, L10n.Groups.roleAdmin)
    }

    /// Канал: вопросы выхода и удаления говорят об отписке и удалении канала.
    func testChannelConfirmationsUseChannelWords() async {
        server.entry = FakeInfoGroups.makeChannelEntry(role: .subscriber)
        await model.load()
        model.askLeave()
        XCTAssertEqual(model.confirmationTitle, L10n.Channels.confirmLeaveTitle)
        XCTAssertEqual(model.confirmationMessage, L10n.Channels.confirmLeaveMessage)
        XCTAssertEqual(model.confirmationAction, L10n.Channels.actionLeave)
        model.askDeleteGroup()
        XCTAssertEqual(model.confirmationTitle, L10n.Channels.confirmDeleteTitle)
        XCTAssertEqual(model.confirmationMessage, L10n.Channels.confirmDeleteMessage)
        XCTAssertEqual(model.confirmationAction, L10n.Channels.actionDelete)
    }

    /// Подтверждение отписки не обещает, что история останется на телефоне.
    func testChannelLeaveMessageHasNoHistoryPromise() {
        for language in ["ru", "en", "de"] {
            let text = Localizer.string("channels.confirm.leaveMessage", language: language)
            XCTAssertFalse(text.localizedCaseInsensitiveContains("история"), "\(language): \(text)")
            XCTAssertFalse(text.localizedCaseInsensitiveContains("history"), "\(language): \(text)")
            XCTAssertFalse(text.localizedCaseInsensitiveContains("verlauf"), "\(language): \(text)")
            XCTAssertFalse(text.localizedCaseInsensitiveContains("телефон"), "\(language): \(text)")
            XCTAssertFalse(text.localizedCaseInsensitiveContains("phone"), "\(language): \(text)")
        }
    }

    /// Группа: заголовки, список участников, выход и удаление — прежние, исчезающие на месте.
    func testGroupKeepsGroupWords() async {
        server.entry = FakeInfoGroups.makeEntry(role: .owner)
        await model.load()
        XCTAssertFalse(model.isChannel)
        XCTAssertEqual(model.infoTitle, L10n.Groups.infoTitle)
        XCTAssertEqual(model.countText, L10n.Groups.memberCount(3))
        XCTAssertEqual(model.membersTitle, L10n.Groups.infoMembers)
        XCTAssertEqual(model.leaveTitle, L10n.Groups.actionLeave)
        XCTAssertEqual(model.deleteTitle, L10n.Groups.actionDelete)
        XCTAssertTrue(model.showsDisappear)
        XCTAssertNil(model.keyNoteText)
        XCTAssertNil(model.memberRows.first { $0.id == FakeInfoGroups.plainMemberID }?.roleText)
        model.askLeave()
        XCTAssertEqual(model.confirmationTitle, L10n.Groups.confirmLeaveTitle)
        XCTAssertEqual(model.confirmationMessage, L10n.Groups.confirmLeaveMessage)
        XCTAssertEqual(model.confirmationAction, L10n.Groups.actionLeave)
    }
}

/// Фейк сервера групп для «Инфо о группе»: одна группа, заявки, жалобы и разбор.
@MainActor
private final class FakeInfoGroups: GroupsBackend {
    /// id группы теста.
    static let groupID = "11111111-1111-1111-1111-111111111111"
    /// Мой `member_id`.
    static let myMemberID = "aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa"
    /// `member_id` админа (мой контакт).
    static let adminMemberID = "bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb"
    /// `member_id` участника без моего контакта.
    static let plainMemberID = "cccccccc-cccc-cccc-cccc-cccccccccccc"

    /// Группа для `GET /v1/groups/{id}`.
    var entry: GroupEntry?
    /// Отказ любого маршрута.
    var failure: GroupFailure?
    /// Отказ выхода из группы.
    var leaveFailure: GroupFailure?
    /// Заявки на вступление.
    var requests: [[String: Any]] = []
    /// Действие до возврата заявок.
    var onRequests: (() async -> Void)?
    /// Жалобы.
    var reports: [[String: Any]] = []
    /// Вызовы по порядку.
    private(set) var calls: [String] = []
    /// Тела `PATCH` группы по порядку (проверка полей вроде `disappear_s`).
    private(set) var patches: [[String: Any]] = []
    /// Действия разбора жалоб по порядку.
    private(set) var resolveActions: [String] = []

    /// Группа с тремя участниками и заданной моей ролью.
    static func makeEntry(role: GroupRole) -> GroupEntry {
        let group = ChatGroup(id: groupID, title: "Семья", photoVersion: nil, myRole: role, myMemberID: myMemberID,
                              joinApproval: true, muted: false, memberCount: 3, createdAt: Date())
        let members = [
            GroupMember(memberID: myMemberID, role: role, contactID: nil, me: true, avatarVersion: nil, devices: [1]),
            GroupMember(memberID: adminMemberID, role: .admin, contactID: "c1", me: false, avatarVersion: nil, devices: [1]),
            GroupMember(memberID: plainMemberID, role: .member, contactID: nil, me: false, avatarVersion: nil, devices: [1]),
        ]
        return GroupEntry(group: group, members: members)
    }

    /// Канал с тремя подписчиками; я — подписчик.
    static func makeChannelEntry(role: GroupRole) -> GroupEntry {
        let group = ChatGroup(id: groupID, title: "Новости", photoVersion: nil, myRole: role, myMemberID: myMemberID,
                              joinApproval: false, muted: false, memberCount: 3, createdAt: Date(), kind: .channel,
                              comments: true, subscriberCount: 3, channelEp: 1)
        let members = [
            GroupMember(memberID: myMemberID, role: role, contactID: nil, me: true, avatarVersion: nil, devices: [1]),
            GroupMember(memberID: adminMemberID, role: .admin, contactID: "c1", me: false, avatarVersion: nil, devices: [1]),
            GroupMember(memberID: plainMemberID, role: .subscriber, contactID: nil, me: false, avatarVersion: nil, devices: [1]),
        ]
        return GroupEntry(group: group, members: members)
    }

    /// id моих групп.
    func list() async throws -> [String] { entry.map { [$0.group.id] } ?? [] }

    /// Группа с участниками.
    func get(_ id: String) async throws -> GroupEntry {
        guard let entry, entry.group.id == id else { throw GroupFailure.notFound }
        return entry
    }

    /// Словари протокола: изменение группы, заявки, жалобы, разбор и выход.
    func call(_ method: String, _ path: String, _ body: [String: Any]?) async throws -> [String: Any] {
        calls.append("\(method) \(path)")
        if let failure { throw failure }
        if path.hasSuffix("/requests") {
            await onRequests?()
            return ["requests": requests]
        }
        if path.hasSuffix("/reports") { return ["reports": reports] }
        if path.contains("/reports/"), let action = body?["action"] as? String {
            resolveActions.append(action)
            return [:]
        }
        if method == "DELETE", path.contains("/members/") {
            if let leaveFailure { throw leaveFailure }
            entry = nil
            return [:]
        }
        if method == "PATCH", let current = entry {
            if let body { patches.append(body) }
            var updated = current
            if let muted = body?["muted"] as? Bool { updated.group.muted = muted }
            if let approval = body?["join_approval"] as? Bool { updated.group.joinApproval = approval }
            if let title = body?["title"] as? String { updated.group.title = title }
            if let disappear = body?["disappear_s"] as? Int { updated.group.disappearS = disappear }
            self.entry = updated
            return [:]
        }
        return [:]
    }
}
