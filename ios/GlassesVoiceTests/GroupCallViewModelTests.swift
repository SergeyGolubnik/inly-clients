//
//  GroupCallViewModelTests.swift
//  Inly · Тесты · Групповой звонок
//
//  Что делает: модель экрана группового звонка (C-0071 Ф6) — плитки сетки («Вы» первой, метки контактов, инициалы,
//  говорит и микрофон участника), раскладка по числу плиток (1, 2, 4, 6), заголовок и подпись, отказы
//  «В звонке уже 6 человек» и «Не удалось подключиться к звонку», показ окна при неудачном входе и закрытие «Закрыть».
//  Зачем: экран не гоняет LiveKit — правила считаются по состоянию менеджера и каталога групп, поэтому проверяются
//  без сети и медиасервера (как GroupCallViewModelTest.kt на Android).
//  Связи: GroupCallViewModel, GroupCallManager, GroupCallInfo, GroupEntry, ChatGroup, GroupMember; фейк сервера —
//  GroupCallTests.FakeBackend.
//

import XCTest
@testable import GlassesVoice

/// Модель экрана группового звонка.
@MainActor
final class GroupCallViewModelTests: XCTestCase {
    /// Группа теста.
    private let group = "0d9e8f7a-6b5c-4d3e-8f2a-1b0c9d8e7f60"
    /// Звонок теста.
    private let callID = "5f2d7c1a-0b3e-4e8f-9a61-3c2b1d0e9f77"

    // MARK: - Сетка

    /// Плитки: «Вы» первой, дальше участники в порядке менеджера — метка контакта, «Участник» и фото-флаги.
    func testTilesStartWithMeAndUseContactLabels() {
        // Группа с двумя участниками: один — мой контакт (метка «Боб»), второй неизвестен.
        let entry = GroupEntry(group: ChatGroup(id: group, title: "Семья", photoVersion: nil, myRole: .owner, myMemberID: "aaa",
                                                joinApproval: false, muted: false, memberCount: 3, createdAt: Date(timeIntervalSince1970: 0)),
                               members: [GroupMember(memberID: "aaa", role: .owner, contactID: nil, me: true, avatarVersion: nil, devices: [1]),
                                         GroupMember(memberID: "bbb", role: .member, contactID: "c2", me: false, avatarVersion: nil, devices: [1]),
                                         GroupMember(memberID: "ccc", role: .member, contactID: "c3", me: false, avatarVersion: nil, devices: [1])])
        let tiles = GroupCallViewModel.tiles(
            participants: [GroupCallManager.Participant(identity: "bbb:1", memberID: "bbb", speaking: true, micOn: true, cameraOn: true,
                                                        secured: true),
                           GroupCallManager.Participant(identity: "ccc:1", memberID: "ccc", speaking: false, micOn: false, cameraOn: false,
                                                        secured: false)],
            call: GroupCallInfo(id: callID, groupID: group), entry: entry,
            labels: { $0 == "c2" ? "Боб" : nil }, micOn: true, cameraOn: false)
        XCTAssertEqual(tiles.count, 3)
        XCTAssertEqual(tiles[0].name, L10n.Groups.memberMe)
        XCTAssertNil(tiles[0].identity)
        XCTAssertFalse(tiles[0].video)
        XCTAssertTrue(tiles[0].micOn)
        XCTAssertEqual(tiles[1].name, "Боб")
        XCTAssertEqual(tiles[1].initials, "Б")
        XCTAssertEqual(tiles[1].identity, "bbb:1")
        XCTAssertTrue(tiles[1].video)
        XCTAssertTrue(tiles[1].speaking)
        XCTAssertTrue(tiles[1].secured)
        XCTAssertEqual(tiles[2].name, L10n.Groups.memberUnknown)
        XCTAssertEqual(tiles[2].initials, InlyAvatar.initials(of: L10n.Groups.memberUnknown))
        XCTAssertFalse(tiles[2].micOn)
        XCTAssertFalse(tiles[2].secured)
    }

    /// Плиток не больше предела звонка: седьмой участник комнаты в сетку не попадает.
    func testTilesStopAtCallLimit() {
        let participants = (0..<8).map { index in
            GroupCallManager.Participant(identity: "m\(index):1", memberID: "m\(index)", micOn: true)
        }
        let tiles = GroupCallViewModel.tiles(participants: participants, call: GroupCallInfo(id: callID, groupID: group), entry: nil,
                                             labels: { _ in nil }, micOn: true, cameraOn: true)
        XCTAssertEqual(tiles.count, GroupCallInfo.max)
    }

    /// Раскладка: 1–2 плитки — колонка, 3+ — две колонки (2×2 и 2×3).
    func testColumnsByTileCount() {
        XCTAssertEqual(GroupCallViewModel.columns(count: 1), 1)
        XCTAssertEqual(GroupCallViewModel.columns(count: 2), 1)
        XCTAssertEqual(GroupCallViewModel.columns(count: 3), 2)
        XCTAssertEqual(GroupCallViewModel.columns(count: 4), 2)
        XCTAssertEqual(GroupCallViewModel.columns(count: 6), 2)
    }

    // MARK: - Шапка и ошибки

    /// В покое: «Без названия» (группы нет), «1 участник», окна нет.
    func testIdleValues() {
        let model = GroupCallViewModel(manager: manager())
        XCTAssertEqual(model.title, L10n.Groups.chatUntitled)
        XCTAssertEqual(model.subtitle, L10n.Groups.memberCount(1))
        XCTAssertFalse(model.isPresented)
        XCTAssertNil(model.errorText)
    }

    /// Текст отказа: предел — «В звонке уже 6 человек», прочее — «Не удалось подключиться», конец звонка — без текста.
    func testErrorTextByCode() {
        XCTAssertEqual(GroupCallViewModel.errorText(for: "group_call_full"), L10n.GroupCall.full)
        XCTAssertEqual(GroupCallViewModel.errorText(for: "group_calls_off"), L10n.GroupCall.failed)
        XCTAssertEqual(GroupCallViewModel.errorText(for: GroupCallManager.connectError), L10n.GroupCall.failed)
        XCTAssertNil(GroupCallViewModel.errorText(for: GroupCallManager.endedError))
        XCTAssertNil(GroupCallViewModel.errorText(for: nil))
    }

    /// Отказ «в звонке уже 6 человек»: окно показано с текстом, «Закрыть» его закрывает.
    func testFullRefusalOpensWindowUntilClosed() async {
        let backend = GroupCallTests.FakeBackend()
        let manager = manager(backend: backend)
        let model = GroupCallViewModel(manager: manager)
        let ok = await manager.start(groupID: group, video: true)
        XCTAssertFalse(ok)
        XCTAssertTrue(model.isPresented)
        XCTAssertEqual(model.errorText, L10n.GroupCall.full)
        model.close()
        XCTAssertFalse(model.isPresented)
        XCTAssertNil(model.errorText)
    }

    /// Другой отказ сервера (звонки выключены) — «Не удалось подключиться к звонку».
    func testOtherRefusalText() async {
        let backend = GroupCallTests.FakeBackend()
        backend.failure = GroupCallError(code: "group_calls_off")
        let manager = manager(backend: backend)
        let model = GroupCallViewModel(manager: manager)
        _ = await manager.start(groupID: group, video: false)
        XCTAssertTrue(model.isPresented)
        XCTAssertEqual(model.errorText, L10n.GroupCall.failed)
        model.close()
        XCTAssertFalse(model.isPresented)
    }

    /// Кнопки зовут менеджер: микрофон и камера переключаются от его состояния.
    func testTogglesFollowManager() {
        let model = GroupCallViewModel(manager: manager())
        XCTAssertFalse(model.micOn)
        model.toggleMic()
        model.toggleCamera()
        XCTAssertFalse(model.micOn)
        XCTAssertFalse(model.cameraOn)
    }

    // MARK: - Вспомогательное

    /// Менеджер с фейком сервера (по умолчанию — отказ `group_call_full`).
    private func manager(backend fake: GroupCallTests.FakeBackend? = nil) -> GroupCallManager {
        GroupCallManager(backend: fake ?? GroupCallTests.FakeBackend(), keys: GroupCallKeyChannel())
    }
}
