//
//  CommunicationViewModelTests.swift
//  Inly · Тесты «Общения»
//
//  Что делает: вкладка «Общение» и её сервис — пустое состояние после загрузки, строки с метками и подписями, ошибка
//  загрузки, «Перезвонить» из недавних, ссылка снаружи открывает лист, начало звонка закрывает листы; погашение
//  добавляет контакт, удаление стирает метку, блок меняет строку; тихая проверка «мне дозвонятся» (19.10).
//  Зачем: план «Общение», фаза 4, §11 (`CommunicationViewModelTests`): ни одного пустого списка, ≤ 3 касаний.
//  Связи: CommunicationViewModel, CommunicationService, ContactsStore, FakeCommunicationBackend, CallEngine (фейки),
//  ServerFeatures, AppNavigation.
//

import XCTest
import UserNotifications
@testable import GlassesVoice

/// Тесты вкладки «Общение».
@MainActor
final class CommunicationViewModelTests: XCTestCase {
    /// Сервер «Общения».
    private var backend: FakeCommunicationBackend!
    /// Сервис «Общения».
    private var service: CommunicationService!
    /// Движок звонков.
    private var engine: CallEngine!
    /// Флаги сервера.
    private var features: ServerFeatures!
    /// Переходы.
    private var navigation: AppNavigation!
    /// Модель вкладки.
    private var model: CommunicationViewModel!
    /// Имя набора настроек.
    private let suite = "CommunicationViewModelTests"

    /// Свежие фейки.
    override func setUp() async throws {
        backend = FakeCommunicationBackend()
        let defaults = UserDefaults(suiteName: suite)!
        defaults.removePersistentDomain(forName: suite)
        service = CommunicationService(backend: backend, store: ContactsStore(defaults: defaults))
        engine = CallEngine(backend: FakeCallBackend(), audio: FakeCallAudio(), microphone: PreviewMicrophonePermission(granted: true),
                            makeSignal: { CallSignalClient(transport: FakeCallTransport(), delays: [0], grace: 30) })
        features = ServerFeatures(client: { nil })
        features.apply(BackendFeatures(json: ["features": ["calls": true, "messages": true, "attachments": true]]))
        navigation = AppNavigation()
        model = CommunicationViewModel(service: service, calls: engine, features: features, navigation: navigation)
    }

    /// Первый запуск без кэша: не показывать отказ до проверки, но не скрывать реальную недоступность.
    func testCallsUnavailableOnlyAfterInitialCheck() async {
        let client = BackendStub.client()
        let directory = ServerDirectory(defaults: UserDefaults(suiteName: suite)!, fetch: { _ in nil }, defaultURL: client.baseURL)
        let flags = ServerFeatures(client: { client }, directory: directory)
        let chats = CommunicationViewModel(service: service, calls: engine, features: flags, navigation: navigation)
        await chats.onAppear()
        XCTAssertTrue(chats.isLoading)
        XCTAssertFalse(chats.isAvailable)
        XCTAssertFalse(chats.showsCallsUnavailable)

        await flags.refresh()
        XCTAssertFalse(chats.isLoading)
        XCTAssertTrue(chats.showsCallsUnavailable)

        flags.apply(BackendFeatures(json: ["features": ["calls": true]]))
        XCTAssertTrue(chats.isAvailable)
        XCTAssertFalse(chats.showsCallsUnavailable)
        flags.apply(BackendFeatures(json: ["features": ["calls": false]]))
        XCTAssertTrue(chats.showsCallsUnavailable)
    }

    /// Нет контактов и недавних — пустое состояние (только после загрузки).
    func testEmptyStateAfterLoad() async {
        XCTAssertFalse(model.showsEmptyState, "no empty state before the first load")
        await model.onAppear()
        XCTAssertTrue(model.showsEmptyState)
    }

    /// Строки: метка или «Контакт Inly», «давно не в сети».
    func testContactRows() async {
        backend.contactsList = [ContactRecord(id: "c1", peerLastSeenAt: Date()),
                                ContactRecord(id: "c2", peerLastSeenAt: Date(timeIntervalSinceNow: -30 * 86400))]
        service.store.setLabel("Анна Петрова", for: "c1")
        await model.onAppear()
        XCTAssertFalse(model.showsEmptyState)
        XCTAssertEqual(model.contactRows.map(\.title), ["Анна Петрова", L10n.Communication.contactUnnamed])
        XCTAssertEqual(model.contactRows.first?.initials, "АП")
        XCTAssertEqual(model.contactRows.last?.subtitle, L10n.Communication.contactSeenLongAgo)
    }

    /// Ошибка первой загрузки — карточка с «Повторить».
    func testLoadFailure() async {
        backend.failure = .network("offline")
        await model.onAppear()
        XCTAssertEqual(model.loadFailureText, L10n.Communication.loadFailed)
    }

    /// Список «как в WhatsApp»: звонок контакту — подписью в строке контакта, свежие сверху; касание контакта —
    /// экран контакта push-переходом.
    func testChatListAndRecall() async {
        backend.contactsList = [ContactRecord(id: "c1"), ContactRecord(id: "c2")]
        [RecentCall(id: "r1", outgoing: true, viaLink: false, contactID: "c2", createdAt: Date()),
                              RecentCall(id: "r2", outgoing: true, viaLink: true)].reversed().forEach(service.record)
        await model.onAppear()
        XCTAssertEqual(model.contactRows.map(\.id), ["c2", "c1"], "the contact with the latest call goes first")
        XCTAssertTrue(model.contactRows.first?.subtitle?.hasPrefix(L10n.Communication.chatCallOutgoing) == true)
        model.open(contactID: "c1")
        XCTAssertEqual(model.path, [ContactRoute(contactID: "c1")])
    }

    /// Касание уведомления меняет открытый чат. Адресат берётся только из группы, без автоматического вызова.
    func testGroupNotificationReplacesChat() {
        let notices = PushNotificationDelegate()
        notices.onOpenChat = { [navigation] id in navigation?.openChat(contactID: id) }
        let first = UUID().uuidString
        let second = UUID().uuidString
        model.open(contactID: GroupChat.key(first))
        for (kind, id) in [("group_call_missed", second), ("group_message", first), ("group_call", second)] {
            let payload = ["kind": kind, "group_id": id, "contact_id": UUID().uuidString, "call_id": UUID().uuidString]
            notices.handleGroupTap(["inly": payload], action: UNNotificationDefaultActionIdentifier)
            XCTAssertEqual(navigation.tab, .communication)
            model.takePendingChat()
            XCTAssertEqual(model.path, [ContactRoute(contactID: GroupChat.key(id))])
            XCTAssertNil(navigation.pendingChatID)
            XCTAssertNil(navigation.pendingCallID)
            XCTAssertNil(model.sheet)
        }
    }

    /// Чужое действие, личное сообщение или повреждённый id не должны подменить адресата.
    func testGroupNotificationIgnoresUnrelatedActions() {
        let notices = PushNotificationDelegate()
        notices.onOpenChat = { _ in XCTFail("Неожиданный переход в чат") }
        let id = UUID().uuidString
        for action in [UNNotificationDismissActionIdentifier, MessageNotifications.replyActionID] {
            notices.handleGroupTap(["inly": ["kind": "group_message", "group_id": id]], action: action)
        }
        for fields in [["kind": "group_call", "group_id": "bad"], ["kind": "group_call_missed", "call_id": id],
                       ["kind": "message", "group_id": id], ["kind": "channel_post", "group_id": id]] {
            notices.handleGroupTap(["inly": fields], action: UNNotificationDefaultActionIdentifier)
        }
    }

    /// Повтор из «Недавних» до появления вкладки и при открытой другой группе приводит в чат по handle CallKit.
    func testGroupRedialBeforeAndAfterAppearance() async {
        let first = GroupChat.key(UUID().uuidString)
        let second = GroupChat.key(UUID().uuidString)
        navigation.openCall(contactID: first)
        await model.onAppear()
        XCTAssertEqual(model.path, [ContactRoute(contactID: first)])
        for id in [second, first, first] {
            navigation.openCall(contactID: id)
            model.takePendingChat()
            XCTAssertEqual(model.path, [ContactRoute(contactID: id)])
            XCTAssertNil(model.sheet)
            XCTAssertNil(navigation.pendingCallID)
        }
        navigation.openCall(contactID: "g:bad")
        XCTAssertNil(navigation.pendingChatID)
        XCTAssertNil(navigation.pendingCallID)
        navigation.openCall(contactID: "c1")
        XCTAssertEqual(navigation.takePendingCallID(), "c1")
    }

    /// Поиск по имени (метке) без учёта регистра.
    func testSearch() async {
        backend.contactsList = (1...6).map { ContactRecord(id: "c\($0)") }
        service.store.setLabel("Anna", for: "c1")
        await model.onAppear()
        XCTAssertTrue(model.showsSearch)
        model.searchText = "an"
        XCTAssertEqual(model.contactRows.map(\.id), ["c1"])
    }

    /// Ссылка снаружи — лист по коду; звонок начался — листы закрываются.
    func testPendingLinkAndCallClosesSheets() {
        navigation.openLink(code: "7K2M9QXA")
        model.takePendingLink()
        XCTAssertEqual(model.sheet, .incomingLink(code: "7K2M9QXA"))
        model.callShown(true)
        XCTAssertNil(model.sheet)
    }

    /// Тихая проверка связи (владелец 19.10): предупреждение — только когда iOS запретила уведомления и VoIP нет.
    func testUnreachableWarningOnlyWhenNothingDelivers() {
        XCTAssertNil(model.unreachableWarning, "notifications allowed — no warning")
        model.notificationsDenied = { true }
        model.callKitToken = { "voip-token" }
        XCTAssertNil(model.unreachableWarning, "CallKit rings by VoIP push without notifications")
        model.callKitToken = { nil }
        XCTAssertEqual(model.unreachableWarning, L10n.Communication.readinessUnreachable)
    }

    /// Погашение добавляет контакт; удаление стирает его и метку; блок отмечает строку.
    func testServiceIntents() async throws {
        backend.redeemResult = (ContactRecord(id: "c9"), "Mark")
        let result = try await service.redeem(code: "7K2M9QXA", via: .qr)
        XCTAssertEqual(result.fromLabel, "Mark")
        XCTAssertEqual(service.contacts.map(\.id), ["c9"])
        service.store.setLabel("Mark", for: "c9")
        try await service.setBlocked(true, contactID: "c9")
        XCTAssertEqual(service.contacts.first?.blocked, true)
        try await service.delete(contactID: "c9")
        XCTAssertTrue(service.contacts.isEmpty)
        XCTAssertNil(service.store.label(for: "c9"))
        XCTAssertEqual(backend.calls, ["redeem 7K2M9QXA", "block c9 true", "delete c9"])
    }

    /// Ф9c: закреплённые сверху (не больше трёх — уведомление), архив отдельно и находится поиском, «Без звука» уходит
    /// на сервер, удаление — только после вопроса.
    func testPinArchiveMuteDelete() async {
        backend.contactsList = (1...4).map { ContactRecord(id: "c\($0)") }
        [RecentCall(id: "r1", outgoing: true, viaLink: false, contactID: "c1", createdAt: Date())].reversed().forEach(service.record)
        service.store.setLabel("Mark", for: "c4")
        await model.onAppear()
        XCTAssertEqual(model.contactRows.first?.id, "c1")
        model.togglePin(row("c2"))
        XCTAssertEqual(model.contactRows.first?.id, "c2", "a pinned chat goes first")
        XCTAssertEqual(model.contactRows.first?.statusLabel, L10n.Chat.listPinned)
        model.togglePin(row("c3"))
        XCTAssertEqual(model.contactRows.prefix(2).map(\.id), ["c3", "c2"], "the latest pin is on top")
        model.togglePin(row("c1"))
        model.togglePin(row("c4"))
        XCTAssertEqual(model.chatNotice, L10n.Chat.listPinLimit(ContactsStore.maxPinned))
        model.toggleArchive(row("c4"))
        XCTAssertFalse(model.contactRows.contains { $0.id == "c4" })
        XCTAssertEqual(model.archivedRows.map(\.id), ["c4"])
        model.searchText = "mar"
        XCTAssertEqual(model.contactRows.map(\.id), ["c4"], "search finds archived chats too")
        XCTAssertTrue(model.archivedRows.isEmpty)
        model.searchText = ""
        await model.toggleMute(row("c1"))
        XCTAssertTrue(backend.calls.contains("muted c1 true"))
        XCTAssertTrue(row("c1").muted)
        let candidate = row("c1")
        model.askDelete(candidate)
        XCTAssertFalse(backend.calls.contains("delete c1"), "nothing is deleted before the answer")
        model.deleteCandidate = nil
        await model.confirmDelete(candidate)
        XCTAssertNil(model.deleteCandidate)
        XCTAssertTrue(backend.calls.contains("delete c1"))
        XCTAssertFalse(model.contactRows.contains { $0.id == "c1" })
    }

    /// Строка чата по id — из списка или из архива.
    private func row(_ id: String) -> ContactRowModel {
        (model.contactRows + model.archivedRows).first { $0.id == id }!
    }

    /// C-0051: группа из `GroupsService` — строкой с ключом `g:<id>`: название, «N участников», без звонка и без
    /// «Удалить чат» (у группы только «Выйти» в «Инфо о группе»).
    func testGroupRows() async {
        let server = FakeGroupsServer()
        server.entry = GroupEntry(
            group: ChatGroup(id: FakeGroupsServer.groupID, title: "Семья", photoVersion: nil, myRole: .owner,
                             myMemberID: "aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa", joinApproval: true, muted: false,
                             memberCount: 3, createdAt: Date(timeIntervalSince1970: 1)),
            members: [])
        model = CommunicationViewModel(service: service, calls: engine, features: features, navigation: navigation,
                                       groups: GroupsService(backend: server, engine: nil, fileURL: nil))
        await model.onAppear()
        let key = GroupChat.key(FakeGroupsServer.groupID)
        XCTAssertEqual(model.contactRows.map(\.id), [key], "a group is a chat row with the g:<id> key")
        XCTAssertFalse(model.showsEmptyState, "a group alone is not an empty state")
        let group = row(key)
        XCTAssertTrue(group.isGroup)
        XCTAssertEqual(group.title, "Семья")
        XCTAssertEqual(group.initials, "С")
        XCTAssertFalse(group.canCall, "groups have no calls yet")
        XCTAssertEqual(group.subtitle, L10n.Groups.memberCount(3))
        model.toggleArchive(group)
        XCTAssertEqual(model.archivedRows.map(\.id), [key], "the group archives like a contact")
        XCTAssertEqual(model.contactRows.map(\.id), [])
        let actions = model.chatActions.trailing(for: group).map(\.title)
        XCTAssertFalse(actions.contains(L10n.Chat.listDelete), "a group chat has no «Delete chat»")
        XCTAssertTrue(actions.contains(L10n.Chat.listMute))
    }

    /// Подпись звонка не двигает строку. Сверяем только известные комнаты доступных групп.
    func testKnownRoomPreviewAndReturnToList() async throws {
        let server = FakeGroupsServer()
        let id = FakeGroupsServer.groupID
        let group = ChatGroup(id: id, title: "Семья", photoVersion: nil, myRole: .member,
                              myMemberID: "me", joinApproval: true, muted: false, memberCount: 3, createdAt: Date())
        server.entry = GroupEntry(group: group, members: [])
        let groups = GroupsService(backend: server, engine: nil, fileURL: nil)
        let backend = GroupCallTests.FakeBackend()
        let manager = GroupCallManager(backend: backend, keys: GroupCallKeyChannel())
        model = CommunicationViewModel(service: service, calls: engine, features: features, navigation: navigation,
                                       groups: groups, groupCalls: manager)
        await model.onAppear()
        let key = GroupChat.key(id)
        let original = row(key)
        var reads = 0
        backend.beforeReply = { reads += 1 }
        await model.refreshKnownCalls()
        XCTAssertEqual(reads, 0)
        manager.onCall(GroupCallInfo(id: "other", groupID: "missing", participants: ["a"]))
        manager.onCall(GroupCallInfo(id: "live", groupID: id, participants: ["a", "b"]))
        XCTAssertEqual(row(key).subtitle, L10n.GroupCall.banner(2))
        XCTAssertEqual(row(key).lastActivity, original.lastActivity)
        backend.current = GroupCallInfo(id: "live", groupID: id, participants: ["a"])
        await model.refreshKnownCalls()
        XCTAssertEqual(row(key).subtitle, L10n.GroupCall.banner(1))
        XCTAssertEqual(reads, 1)
        backend.current = nil
        await model.refreshKnownCalls()
        XCTAssertEqual(row(key), original)
        XCTAssertEqual(reads, 2)
        let channel = ChatGroup(id: id, title: "Канал", photoVersion: nil, myRole: .owner, myMemberID: "me",
                                joinApproval: false, muted: false, memberCount: 3, createdAt: Date(), kind: .channel)
        server.entry = GroupEntry(group: channel, members: [])
        try await groups.refresh(id)
        manager.onCall(GroupCallInfo(id: "old", groupID: id, participants: ["a"]))
        await model.refreshKnownCalls()
        XCTAssertEqual(row(key).subtitle, ContactRowModel(group: channel).subtitle)
        XCTAssertEqual(reads, 2)
    }
}
