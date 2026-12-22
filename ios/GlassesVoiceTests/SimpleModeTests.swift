//
//  SimpleModeTests.swift
//  Inly · Простой режим · F34
//
//  Что делает: проверяет избранное, ограничения адресатов и обычный аудиовызов в одно касание.
//  Зачем: не звонить группе, удалённому контакту или собеседнику, ставшему недоступным после показа карточки.
//  Связи: CommunicationViewModel, ContactsStore, FakeCallBackend, FakeGroupsServer, SimpleChats.
//

import SwiftUI
import XCTest
@testable import GlassesVoice

/// Тесты без сети, реальных разрешений и CallKit.
@MainActor
final class SimpleModeTests: XCTestCase {
    /// Отдельный набор настроек.
    private var defaults: UserDefaults!
    /// Выбор и настройки вкладки.
    private var store: ContactsStore!
    /// Сервер звонков, запоминающий попытки.
    private var calls: FakeCallBackend!
    /// Контакты.
    private var contacts: FakeCommunicationBackend!
    /// Управляемое членство в группе.
    private var groups: FakeGroupsServer!
    /// Модель вкладки.
    private var model: CommunicationViewModel!

    /// Новый профиль, два контакта и группа.
    override func setUp() async throws {
        let suite = "SimpleModeTests"
        defaults = UserDefaults(suiteName: suite)!
        defaults.removePersistentDomain(forName: suite)
        store = ContactsStore(defaults: defaults)
        contacts = FakeCommunicationBackend()
        contacts.contactsList = [ContactRecord(id: "a"), ContactRecord(id: "b")]
        groups = FakeGroupsServer()
        let group = ChatGroup(id: "family", title: "Family", photoVersion: nil, myRole: .member, myMemberID: "me",
                              joinApproval: true, muted: false, memberCount: 2, createdAt: Date())
        groups.entry = GroupEntry(group: group, members: [])
        await prepare(granted: true)
    }

    /// Разрешить или отклонить запрос микрофона в штатном движке.
    private func prepare(granted: Bool) async {
        calls = FakeCallBackend()
        let engine = CallEngine(backend: calls, audio: FakeCallAudio(), microphone: PreviewMicrophonePermission(granted: granted),
                                makeSignal: { CallSignalClient(transport: FakeCallTransport(), delays: [0], grace: 30) })
        let features = ServerFeatures(client: { nil })
        features.apply(BackendFeatures(json: ["features": ["calls": true, "messages": true]]))
        model = CommunicationViewModel(service: CommunicationService(backend: contacts, store: store),
                                       calls: engine, features: features, navigation: AppNavigation(),
                                       groups: GroupsService(backend: groups, engine: nil, fileURL: nil))
        model.groups?.onGroupRemoved = store.removedGroup
        await model.onAppear()
    }

    /// Нет автоматического выбора. Порядок не следует за активностью, закрепами, поиском или отключением режима.
    func testPersistsOrderedSelectionIndependently() async {
        XCTAssertFalse(store.simpleMode)
        XCTAssertTrue(model.favoriteRows.isEmpty)
        store.simpleMode = true
        store.setPinned(true, for: "a")
        for id in ["b", "g:family", "a", "b"] { store.setFavorite(true, for: id) }
        model.searchText = "No match"
        XCTAssertTrue(model.contactRows.isEmpty)
        await model.refresh()
        XCTAssertEqual(model.favoriteRows.map(\.id), ["b", "g:family", "a"])
        let reloaded = ContactsStore(defaults: defaults)
        XCTAssertTrue(reloaded.simpleMode)
        XCTAssertEqual(reloaded.favorites, ["b", "g:family", "a"])
        reloaded.simpleMode = false
        reloaded.setFavorite(false, for: "g:family")
        let reopened = ContactsStore(defaults: defaults)
        XCTAssertEqual(reopened.favorites, ["b", "a"])
        XCTAssertNil(reopened.pinned["b"])
        XCTAssertNotNil(reopened.pinned["a"])
        XCTAssertTrue(reopened.archived.isEmpty)
        XCTAssertFalse(reopened.simpleMode)
    }

    /// Контакты и группы приходят по разным маршрутам. При выходе освобождаем закреп без очистки истории.
    func testGroupPreferencesPersistUntilLeave() async throws {
        let id = "g:family"
        store.setFavorite(true, for: id)
        store.setArchived(true, for: id)
        store.setPinnedMessage("message", pinned: true, for: id)
        await model.refresh()
        XCTAssertTrue(model.favoriteRows.isEmpty)
        XCTAssertTrue(store.archived.contains(id))
        XCTAssertEqual(store.pinnedMessages[id], ["message"])
        store.setArchived(false, for: id)
        store.setPinned(true, for: id)
        await model.refresh()
        XCTAssertEqual(model.favoriteRows.map(\.id), [id])
        XCTAssertNotNil(store.pinned[id])
        try await model.groups?.leave("family")
        XCTAssertTrue(model.favoriteRows.isEmpty)
        XCTAssertFalse(store.favorites.contains(id))
        XCTAssertNil(store.pinned[id])
        XCTAssertEqual(store.pinnedMessages[id], ["message"])
    }

    /// Нельзя выбрать канал, архив, заблокированного или удалённого. Отзыв членства убирает группу с карточек.
    func testOnlyAvailablePeopleAndGroups() async {
        store.simpleMode = true
        for id in ["b", "g:family", "a", "gone"] { store.setFavorite(true, for: id) }
        store.setArchived(true, for: "b")
        contacts.contactsList = [ContactRecord(id: "a", blocked: true), ContactRecord(id: "b"), ContactRecord(id: "gone", deleted: true)]
        await model.refresh()
        XCTAssertEqual(model.favoriteRows.map(\.id), ["g:family"])
        groups.entry?.group.kind = .channel
        await model.refresh()
        XCTAssertTrue(model.simpleCandidates.isEmpty)
        XCTAssertTrue(model.favoriteRows.isEmpty)
        groups.entry = nil
        contacts.contactsList = []
        await model.refresh()
        XCTAssertTrue(model.favoriteRows.isEmpty)
        XCTAssertFalse(store.favorites.contains("a"))
        XCTAssertTrue(store.archived.isEmpty)
    }

    /// Открытие чата не звонит. Только кнопка доступного избранного запускает один аудиовызов без листа.
    func testSingleTapGoesThroughAudioSetup() async throws {
        store.setFavorite(true, for: "b")
        store.setFavorite(true, for: "g:family")
        await model.callFavorite("b")
        store.simpleMode = true
        model.open(contactID: "b")
        XCTAssertEqual(model.path, [ContactRoute(contactID: "b")])
        model.path = []
        await model.callFavorite("a")
        await model.callFavorite("g:family")
        try await model.service.setBlocked(true, contactID: "b")
        await model.callFavorite("b")
        XCTAssertTrue(calls.requests.isEmpty)
        try await model.service.setBlocked(false, contactID: "b")
        await model.callFavorite("b")
        await model.callFavorite("b")
        XCTAssertNil(model.sheet)
        XCTAssertEqual(calls.requests.map(\.target), [.contact(id: "b")])
        XCTAssertEqual(calls.requests.first?.video, false)
    }

    /// Отказ в микрофоне останавливает вызов до сервера.
    func testPermissionStillRequired() async {
        await prepare(granted: false)
        store.simpleMode = true
        store.setFavorite(true, for: "a")
        await model.callFavorite("a")
        XCTAssertTrue(calls.requests.isEmpty)
        XCTAssertTrue(model.isCallShown)
    }

    /// Без сети контакты не подставляются, группа остаётся доступной из локального каталога.
    func testCachedGroupAfterFirstContactFailure() async {
        store.simpleMode = true
        store.setFavorite(true, for: "g:family")
        contacts.failure = .network("offline")
        await prepare(granted: false)
        XCTAssertNotNil(model.loadFailureText)
        XCTAssertTrue(model.showsSimpleChats)
        XCTAssertEqual(model.favoriteRows.map(\.id), ["g:family"])
    }

    /// Обе команды доступны группе без отправки при открытии и без вмешательства в черновик.
    func testOpenFavoriteGroup() async throws {
        store.simpleMode = true
        store.setFavorite(true, for: "g:family")
        let row = try XCTUnwrap(model.favoriteRows.first)
        model.open(contactID: row.id)
        let route = try XCTUnwrap(model.path.first)
        let backend = FakeMessagesBackend()
        let messages = MessagesService(backend: backend, store: MessagesStore(fileURL: nil))
        messages.store.setDraft("Tea", for: row.id)
        let chat = ContactChatViewModel(contactID: route.contactID, service: model.service, messages: messages, groups: model.groups)
        defer { chat.onDisappear(); messages.cleaner.stop() }
        await chat.onAppear()
        XCTAssertTrue(chat.canShop)
        XCTAssertEqual(chat.arrivalPhrases.first, L10n.Chat.arrivalHome)
        XCTAssertEqual(chat.composerText, "Tea")
        XCTAssertTrue(backend.sent.isEmpty)
        XCTAssertTrue(calls.requests.isEmpty)
        let scene = try XCTUnwrap(UIApplication.shared.connectedScenes.compactMap { $0 as? UIWindowScene }.first)
        let container = AppContainer.preview()
        container.communication.store.simpleMode = true
        let view = NavigationStack { ContactChatScreen(viewModel: chat) }
            .environment(container)
            .tint(InlyColor.accent)
            .dynamicTypeSize(.accessibility3)
        let host = UIHostingController(rootView: view)
        let window = UIWindow(windowScene: scene)
        window.rootViewController = host
        window.isHidden = false
        defer { window.isHidden = true }
        host.view.layoutIfNeeded()
        let image = UIGraphicsImageRenderer(bounds: host.view.bounds).image { _ in
            host.view.drawHierarchy(in: host.view.bounds, afterScreenUpdates: true)
        }
        let shot = XCTAttachment(image: image)
        shot.name = "simple-group"
        shot.lifetime = .keepAlways
        add(shot)
    }

    /// Узкое окно с длинным именем растёт по высоте при максимальном Dynamic Type.
    func testLongFavoriteWithDynamicType() throws {
        store.simpleMode = true
        store.setLabel("Maximilian Alexander Müller-Lichtenstein", for: "a")
        store.setFavorite(true, for: "a")
        store.setFavorite(true, for: "g:family")
        let view = SimpleChats(model: model, page: .constant(.favorites)).frame(width: 310).inlyBackdrop().tint(InlyColor.accent)
        let regular = try XCTUnwrap(ImageRenderer(content: view.dynamicTypeSize(.large)).uiImage)
        let large = try XCTUnwrap(ImageRenderer(content: view.dynamicTypeSize(.accessibility5)).uiImage)
        XCTAssertEqual(large.size.width, regular.size.width)
        XCTAssertGreaterThan(large.size.height, regular.size.height)
        let shot = XCTAttachment(image: large)
        shot.name = "simple-long-name"
        shot.lifetime = .keepAlways
        add(shot)
    }
}
