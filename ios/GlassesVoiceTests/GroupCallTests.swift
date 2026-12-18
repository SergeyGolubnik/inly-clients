//
//  GroupCallTests.swift
//  Inly · Тесты · Групповые звонки
//
//  Что делает: правила ключей кадров (кольцо 0…15, приём только своего звонка и чужой identity, кому слать), разбор
//  ответов сервера и пуша группового звонка, кадры `group_call` / `group_call_ended`, `only` и `caps` в запросах,
//  менеджер без LiveKit (отказ сервера, баннеры по кадрам, звон гаснет), звон без CallKit.
//  Зачем: C-0071 Ф5 — ядро групповых звонков проверяется без сети и медиасервера; правила — как GroupCallKeyRingTest.kt.
//  Связи: GroupCallKeyRing, GroupCallInfo, GroupCallJoin, GroupCallIncomingPush, DeviceChannelEvent, OutgoingMessage,
//  PushProfile, GroupCallManager, GroupCallRinger; фейк сервера — ниже.
//

import XCTest
@testable import GlassesVoice

/// Групповые звонки: ключи, разбор, менеджер.
@MainActor
final class GroupCallTests: XCTestCase {
    /// Сервер групповых звонков в памяти: отвечает заданным, запоминает вызовы.
    final class FakeBackend: GroupCallsBackend {
        /// Ответ на старт и вход (nil — отказ `failure`).
        var ticket: GroupCallJoin?
        /// Отказ сервера.
        var failure = GroupCallError(code: "group_call_full")
        /// Идущий звонок для `active`.
        var current: GroupCallInfo?
        /// Запрос активной комнаты завершится с указанной ошибкой.
        var activeError: GroupCallError?
        /// Доставка кадра, пока ещё не получен ответ HTTP.
        var beforeReply: (() -> Void)?
        /// Имитация HTTP, который не завершился даже после отмены.
        var waitForReply: (() async -> Void)?
        /// Вызовы по порядку.
        private(set) var calls: [String] = []

        /// Старт: билет или отказ.
        func start(groupID: String, clientID: String, video: Bool) async throws -> GroupCallJoin {
            calls.append("start \(groupID) \(video)")
            beforeReply?()
            guard let ticket else { throw failure }
            return ticket
        }

        /// Вход: билет или отказ.
        func join(callID: String) async throws -> GroupCallJoin {
            calls.append("join \(callID)")
            beforeReply?()
            guard let ticket else { throw failure }
            return ticket
        }

        /// Отказ.
        func decline(callID: String) async { calls.append("decline \(callID)") }

        /// Выход.
        func leave(callID: String) async { calls.append("leave \(callID)") }

        /// Идущий звонок.
        func active(groupID: String) async throws -> GroupCallInfo? {
            beforeReply?()
            await waitForReply?()
            if let activeError { throw activeError }
            return current
        }
    }

    /// Группа теста.
    private let group = "0d9e8f7a-6b5c-4d3e-8f2a-1b0c9d8e7f60"
    /// Звонок теста.
    private let callID = "5f2d7c1a-0b3e-4e8f-9a61-3c2b1d0e9f77"

    // MARK: - Ключи

    /// Кольцо: мой ключ 0, смена по кругу 15 → 0, новые байты каждый раз.
    func testKeyRingRotatesAroundSixteen() {
        var n: UInt8 = 0
        let ring = GroupCallKeyRing(groupID: group, callID: callID, identity: "aaa:1") { count in
            n &+= 1
            return Data(repeating: n, count: count)
        }
        XCTAssertEqual(ring.mine.index, 0)
        XCTAssertEqual(ring.mine.key.count, 32)
        XCTAssertEqual(ring.mine.fromMember, "aaa")
        let first = ring.mine.key
        for _ in 0..<15 { ring.rotate() }
        XCTAssertEqual(ring.mine.index, 15)
        XCTAssertEqual(ring.rotate().index, 0)
        XCTAssertNotEqual(ring.mine.key, first)
    }

    /// Приём: только свой звонок и не мой ключ; ушедший участник забыт.
    func testKeyRingAcceptsOnlyOthersInThisCall() {
        let ring = GroupCallKeyRing(groupID: group, callID: callID, identity: "aaa:1")
        let bob = GroupCallKey(groupID: group, callID: callID, fromMember: "bbb", identity: "bbb:2", key: Data(count: 32), index: 3)
        XCTAssertTrue(ring.accept(bob))
        XCTAssertFalse(ring.accept(GroupCallKey(groupID: "other", callID: callID, fromMember: "ccc", identity: "ccc:1", key: Data(count: 32), index: 0)))
        XCTAssertFalse(ring.accept(GroupCallKey(groupID: group, callID: "other", fromMember: "ccc", identity: "ccc:1", key: Data(count: 32), index: 0)))
        XCTAssertFalse(ring.accept(GroupCallKey(groupID: group, callID: callID, fromMember: "aaa", identity: "aaa:1", key: Data(count: 32), index: 0)))
        XCTAssertTrue(ring.has("bbb:2"))
        XCTAssertEqual(ring.known(), [bob])
        ring.forget("bbb:2")
        XCTAssertFalse(ring.has("bbb:2"))
        XCTAssertEqual(ring.known(), [])
    }

    /// Кому слать: member_id без меня (и без моих других устройств) и без повторов.
    func testRecipientsSkipMeAndRepeats() {
        let ring = GroupCallKeyRing(groupID: group, callID: callID, identity: "aaa:1")
        ring.serverMembers(["aaa:1", "bbb:1", "ccc:1"], refreshed: true)
        XCTAssertEqual(ring.joined(["bbb:1", "AAA:2", "bbb:1", "ccc:1"])?.members, ["bbb", "ccc"])
        XCTAssertEqual(groupCallMember("BBB:7"), "bbb")
    }

    /// Исключение одного из трёх: у оставшегося новый ключ, даже если LiveKit ещё держит прежнюю дорожку.
    func testRotationSkipsDepartedMemberInStaleSnapshot() throws {
        let ring = GroupCallKeyRing(groupID: group, callID: callID, identity: "aaa:1")
        ring.serverMembers(["aaa:1", "bbb:1", "ccc:1"], refreshed: true)
        let initial = try XCTUnwrap(ring.joined(["bbb:1", "AAA:2", "bbb:1", "ccc:1"]))
        XCTAssertEqual(initial.members, ["bbb", "ccc"])
        XCTAssertFalse(initial.rotated)
        let change = try XCTUnwrap(ring.serverMembers(["aaa:1", "ccc:1"], refreshed: false))
        XCTAssertEqual(change.key.index, 1)
        XCTAssertTrue(change.rotated)
        XCTAssertFalse(initial.key.key == change.key.key)
        XCTAssertEqual(change.members, ["ccc"])
        XCTAssertNil(ring.serverMembers(["aaa:1", "ccc:1"], refreshed: false))
        XCTAssertNil(ring.joined(["bbb:1"]))
        // Позднее событие не разрешает повторный вход. Свежий GET снова подтверждает номер.
        XCTAssertNil(ring.serverMembers(["aaa:1", "bbb:1", "ccc:1"], refreshed: false))
        XCTAssertNil(ring.left("bbb:1"))
        XCTAssertNil(ring.serverMembers(["aaa:1", "bbb:1", "ccc:1"], refreshed: true))
        let rejoined = try XCTUnwrap(ring.joined(["bbb:1"]))
        XCTAssertEqual(rejoined.members, ["bbb"])
        XCTAssertFalse(rejoined.rotated)
        XCTAssertTrue(rejoined.key == change.key)
        XCTAssertEqual(ring.left("bbb:1")?.key.index, 2)
    }

    /// Два телефона под одним member_id: дождаться ухода прежней identity, игнорировать её повторный выход.
    func testPhoneChangeDuringDelayedRoomDisconnect() throws {
        let ring = GroupCallKeyRing(groupID: group, callID: callID, identity: "aaa:1")
        ring.serverMembers(["aaa:1", "bbb:1", "ccc:1"], refreshed: true)
        let initial = try XCTUnwrap(ring.joined(["bbb:1", "ccc:1"]))
        XCTAssertEqual(initial.newcomers, ["bbb", "ccc"])
        ring.sent(initial)
        let late = GroupCallKey(groupID: group, callID: callID, fromMember: "bbb", identity: "bbb:1", key: Data(count: 32), index: 0)
        let early = GroupCallKey(groupID: group, callID: callID, fromMember: "bbb", identity: "bbb:2", key: Data(count: 32), index: 0)
        XCTAssertTrue(ring.accept(late))
        XCTAssertTrue(ring.accept(early))
        let rotation = try XCTUnwrap(ring.serverMembers(["aaa:1", "ccc:1"], refreshed: false))
        XCTAssertFalse(ring.has("bbb:1"))
        XCTAssertTrue(ring.has("bbb:2"))
        XCTAssertFalse(ring.accept(late))
        XCTAssertTrue(rotation.newcomers.isEmpty)
        XCTAssertEqual(rotation.members, ["ccc"])
        XCTAssertNil(ring.serverMembers(["aaa:1", "bbb:2", "ccc:1"], refreshed: true))
        XCTAssertNil(ring.joined(["bbb:2"]))
        let fresh = try XCTUnwrap(ring.left("bbb:1"))
        XCTAssertEqual(fresh.newcomers, ["bbb"])
        XCTAssertEqual(fresh.members, ["bbb"])
        XCTAssertTrue(fresh.key == rotation.key)
        XCTAssertNil(ring.left("bbb:1"))
        XCTAssertNil(ring.joined(["bbb:1"]))
        XCTAssertNil(ring.left("bbb:1"))
        XCTAssertFalse(ring.accept(late))
        XCTAssertTrue(ring.has("bbb:2"))
        XCTAssertEqual(ring.mine.index, 1)
        XCTAssertEqual(ring.left("bbb:2")?.key.index, 2)
        XCTAssertNil(ring.joined(["bbb:1"]))
        XCTAssertNil(ring.serverMembers(["aaa:1", "bbb:2", "ccc:1"], refreshed: true))
    }

    /// Пропущенная рассылка при входе и поздний ответ старой рассылки не отменяют проверку связки.
    func testRotationPreservesOutstandingBundleChecks() throws {
        let ring = GroupCallKeyRing(groupID: group, callID: callID, identity: "aaa:1")
        ring.serverMembers(["aaa:1", "bbb:1", "ccc:1", "ddd:1", "eee:2"], refreshed: true)
        let initial = try XCTUnwrap(ring.joined(["bbb:1", "ccc:1", "ddd:1"]))
        ring.sent(initial)
        let newPhone = try XCTUnwrap(ring.joined(["eee:2"]))
        let first = try XCTUnwrap(ring.left("bbb:1"))
        XCTAssertEqual(first.newcomers, ["eee"])
        ring.sent(newPhone)
        let second = try XCTUnwrap(ring.left("ccc:1"))
        XCTAssertEqual(second.newcomers, ["eee"])
        ring.sent(second)
        let last = try XCTUnwrap(ring.left("ddd:1"))
        XCTAssertTrue(last.newcomers.isEmpty)
        XCTAssertEqual(last.members, ["eee"])
    }

    /// Один снимок комнаты с обеими identity безопасен при любом порядке записей.
    func testSnapshotWithBothPhonesWaitsForPreviousPhone() throws {
        for snapshot in [["bbb:2", "bbb:1"], ["bbb:1", "bbb:2"]] {
            let ring = GroupCallKeyRing(groupID: group, callID: callID, identity: "aaa:1")
            ring.serverMembers(["aaa:1", "bbb:2"], refreshed: true)
            XCTAssertNil(ring.joined(snapshot))
            let delivery = try XCTUnwrap(ring.left("bbb:1"))
            XCTAssertEqual(delivery.members, ["bbb"])
            XCTAssertTrue(delivery.newcomers.contains("bbb"))
        }
    }

    /// Новый телефон вышел первым. Этот выход не подтверждает отзыв старого телефона.
    func testNewPhoneExitDoesNotReadmitOldPhone() throws {
        let ring = GroupCallKeyRing(groupID: group, callID: callID, identity: "aaa:1")
        ring.serverMembers(["aaa:1", "bbb:1"], refreshed: true)
        _ = try XCTUnwrap(ring.joined(["bbb:1"]))
        let change = try XCTUnwrap(ring.serverMembers(["aaa:1"], refreshed: false))
        XCTAssertNil(ring.joined(["bbb:2"]))
        XCTAssertNil(ring.serverMembers(["aaa:1", "bbb:2"], refreshed: true))
        XCTAssertNil(ring.left("bbb:2"))
        XCTAssertNil(ring.serverMembers(["aaa:1", "bbb:2"], refreshed: true))
        XCTAssertNil(ring.left("bbb:1"))
        let returned = try XCTUnwrap(ring.joined(["bbb:2"]))
        XCTAssertTrue(returned.key == change.key)
        XCTAssertEqual(returned.newcomers, ["bbb"])
    }

    /// Выход мог раньше прийти через LiveKit. Запоздалый кадр сервера не меняет индекс вторично.
    func testMediaExitBeforeServerExitRotatesOnceAndWaitsForBoth() throws {
        let ring = GroupCallKeyRing(groupID: group, callID: callID, identity: "aaa:1")
        ring.serverMembers(["aaa:1", "bbb:1"], refreshed: true)
        XCTAssertEqual(ring.joined(["bbb:1"])?.members, ["bbb"])
        let change = try XCTUnwrap(ring.left("bbb:1"))
        XCTAssertEqual(change.key.index, 1)
        XCTAssertTrue(change.members.isEmpty)
        XCTAssertNil(ring.left("bbb:1"))
        XCTAssertNil(ring.joined(["bbb:1"]))
        XCTAssertNil(ring.serverMembers(["aaa:1", "bbb:1"], refreshed: false))
        XCTAssertNil(ring.serverMembers(["aaa:1"], refreshed: false))
        let rejoined = try XCTUnwrap(ring.serverMembers(["aaa:1", "bbb:1"], refreshed: true))
        XCTAssertEqual(rejoined.members, ["bbb"])
        XCTAssertTrue(rejoined.key == change.key)
    }

    /// Ключи только участникам, подтвердившим оба входа. Пропущенный при обрыве кадр заменяет новый GET.
    func testPendingMemberAndMissedRosterAfterReconnect() throws {
        let ring = GroupCallKeyRing(groupID: group, callID: callID, identity: "aaa:1")
        ring.serverMembers(["aaa:1", "pending:1"], refreshed: true)
        XCTAssertNil(ring.serverMembers(["aaa:1"], refreshed: false))
        XCTAssertEqual(ring.mine.index, 0)
        XCTAssertNil(ring.joined(["bbb:1"]))
        XCTAssertEqual(ring.serverMembers(["aaa:1", "bbb:1"], refreshed: true)?.members, ["bbb"])
        XCTAssertEqual(ring.left("bbb:1")?.key.index, 1)
        XCTAssertNil(ring.joined(["bbb:1"]))
        let rejoined = try XCTUnwrap(ring.serverMembers(["aaa:1", "bbb:1"], refreshed: true))
        XCTAssertEqual(rejoined.key.index, 1)
        XCTAssertEqual(rejoined.members, ["bbb"])
        XCTAssertFalse(rejoined.rotated)
        XCTAssertNil(ring.serverMembers(["aaa:1", "bbb:1"], refreshed: true))
    }

    /// Несколько быстрых исключений. Старая отложенная смена индекса более не применима.
    func testConsecutiveRemovalsLeaveOnlyTheLatestKey() throws {
        let ring = GroupCallKeyRing(groupID: group, callID: callID, identity: "aaa:1")
        ring.serverMembers(["aaa:1", "bbb:1", "ccc:1", "ddd:1"], refreshed: true)
        XCTAssertEqual(ring.joined(["bbb:1", "ccc:1", "ddd:1"])?.members, ["bbb", "ccc", "ddd"])
        let first = try XCTUnwrap(ring.serverMembers(["aaa:1", "ccc:1", "ddd:1"], refreshed: false))
        let second = try XCTUnwrap(ring.left("ccc:1"))
        XCTAssertFalse(first.key == ring.mine)
        XCTAssertTrue(second.key == ring.mine)
        XCTAssertEqual(second.key.index, 2)
        XCTAssertEqual(second.members, ["ddd"])
        XCTAssertNil(ring.left("bbb:1"))
        XCTAssertNil(ring.serverMembers(["aaa:1", "ddd:1"], refreshed: false))
        XCTAssertEqual(ring.mine.index, 2)
    }

    /// При запоздалом событии выхода свежий GET вновь разрешает тот же вход, не дожидаясь отключения LiveKit.
    func testFreshPollRestoresCurrentPhoneAfterStaleLeaveEvent() throws {
        let ring = GroupCallKeyRing(groupID: group, callID: callID, identity: "aaa:1")
        ring.serverMembers(["aaa:1", "bbb:2"], refreshed: true)
        _ = try XCTUnwrap(ring.joined(["bbb:2"]))
        let rotation = try XCTUnwrap(ring.serverMembers(["aaa:1"], refreshed: false))
        XCTAssertNil(ring.serverMembers(["aaa:1", "bbb:2"], refreshed: false))
        let restored = try XCTUnwrap(ring.serverMembers(["aaa:1", "bbb:2"], refreshed: true))
        XCTAssertEqual(restored.key, rotation.key)
        XCTAssertEqual(restored.newcomers, ["bbb"])
    }

    /// Пропущен выход прежнего номера. У того же участника в Inly уже новый номер.
    func testExactIdentityAndStaleEventsCannotRestoreRevokedKey() throws {
        let ring = GroupCallKeyRing(groupID: group, callID: callID, identity: "aaa:1")
        XCTAssertNil(ring.joined(["bbb:1", "ccc:1"]))
        XCTAssertNil(ring.serverMembers(["aaa:1", "bbb:1", "ccc:1"], refreshed: false))
        let initial = try XCTUnwrap(ring.serverMembers(["aaa:1", "bbb:1", "ccc:1"], refreshed: true))
        let replacement = try XCTUnwrap(ring.serverMembers(["aaa:1", "bbb:2", "ccc:1"], refreshed: true))
        XCTAssertEqual(replacement.members, ["ccc"])
        XCTAssertTrue(replacement.rotated)
        XCTAssertNotEqual(initial.key, ring.mine)
        XCTAssertEqual(replacement.key, ring.mine)
        XCTAssertNil(ring.serverMembers(["aaa:1", "bbb:1", "ccc:1"], refreshed: false))
        XCTAssertNil(ring.left("bbb:1"))
        XCTAssertNil(ring.joined(["bbb:1"]))
        XCTAssertNil(ring.left("bbb:1"))
        XCTAssertNil(ring.joined(["bbb:2"]))
        let found = try XCTUnwrap(ring.serverMembers(["aaa:1", "bbb:2", "ccc:1"], refreshed: true))
        XCTAssertEqual(found.newcomers, ["bbb"])
        XCTAssertEqual(found.key, replacement.key)
    }

    /// Материал ключа для LiveKit — base64 байтов, как поле `k` (одинаково с Android).
    func testKeyMaterialIsBase64() {
        let key = GroupCallKey(groupID: group, callID: callID, fromMember: "a", identity: "a:1", key: Data([0, 1, 2, 255]), index: 0)
        XCTAssertEqual(key.material, "AAEC/w==")
    }

    // MARK: - Разбор

    /// Билет входа — по фикстуре `group_calls.join.response`.
    func testJoinParsesFixture() throws {
        let json: [String: Any] = [
            "call": ["id": callID.uppercased(), "group_id": group, "kind": "video", "started_by": "A1", "started_at": 1_797_066_000,
                     "ended_at": NSNull(), "participants": ["A1", "B2"], "identities": ["A1:2", "B2:1"], "max_participants": 6],
            "lk_url": "wss://inly.chat/lk", "token": "jwt", "identity": "B2:1",
            "ice_servers": [["urls": ["turns:turn.inly.chat:443?transport=tcp"], "username": "u", "credential": "c"]], "ttl_s": 3600,
        ]
        let join = try XCTUnwrap(GroupCallJoin(json: json))
        XCTAssertEqual(join.call.id, callID)
        XCTAssertTrue(join.call.video)
        XCTAssertFalse(join.call.ended)
        XCTAssertEqual(join.call.participants, ["a1", "b2"])
        XCTAssertEqual(join.call.identities, ["a1:2", "b2:1"])
        XCTAssertEqual(join.identity, "b2:1")
        XCTAssertEqual(join.iceServers, [VideoIceConfig.Server(urls: ["turns:turn.inly.chat:443?transport=tcp"], username: "u", credential: "c")])
        XCTAssertNil(GroupCallJoin(json: ["lk_url": "x"]))
    }

    /// Без точного списка номеров, с дублем или чужим билетом вход недопустим.
    func testRejectsAmbiguousRosterAndWrongTicket() {
        var info: [String: Any] = ["id": callID, "group_id": group, "participants": ["a", "b"]]
        XCTAssertNil(GroupCallInfo(json: info))
        for entries in [["a:1"], ["a:0", "b:2"], ["a:1", "a:1"], ["b:2", "a:1"], ["a:1", "b:2:1"]] {
            info["identities"] = entries
            XCTAssertNil(GroupCallInfo(json: info))
        }
        info["identities"] = ["a:1", "b:2"]
        XCTAssertNil(GroupCallJoin(json: ["call": info, "lk_url": "ws://localhost", "token": "t", "identity": "b:1"]))
    }

    /// VoIP-пуш группы разбирается, звонок 1:1 — нет (и наоборот).
    func testGroupPushParsing() throws {
        let payload: [AnyHashable: Any] = ["inly": ["kind": "group_call", "call_id": callID.uppercased(), "group_id": group, "video": true,
                                                    "started_by": "A1"]]
        let push = try XCTUnwrap(GroupCallIncomingPush.parse(payload))
        XCTAssertEqual(push, GroupCallIncomingPush(callID: callID, groupID: group, video: true, startedBy: "a1"))
        XCTAssertEqual(push.uuid, UUID(uuidString: callID))
        XCTAssertNil(CallIncomingPush.parse(payload))
        XCTAssertNil(GroupCallIncomingPush.parse(["inly": ["kind": "call", "call_id": callID]]))
        XCTAssertNil(GroupCallIncomingPush.parse(["inly": ["kind": "group_call", "call_id": "x", "group_id": group]]))
    }

    /// Кадры канала устройства `group_call` и `group_call_ended`.
    func testDeviceChannelFrames() {
        let started = DeviceChannelEvent.parse(["type": "group_call", "group_id": group,
                                                "call": ["id": callID, "group_id": group, "kind": "audio", "participants": ["a"], "identities": ["a:1"]]])
        XCTAssertEqual(started, .groupCall(GroupCallInfo(id: callID, groupID: group, participants: ["a"], identities: ["a:1"])))
        XCTAssertEqual(DeviceChannelEvent.parse(["type": "group_call_ended", "group_id": group.uppercased(), "call_id": callID]),
                       .groupCallEnded(groupID: group, callID: callID))
        XCTAssertNil(DeviceChannelEvent.parse(["type": "group_call", "group_id": group]))
    }

    /// `only` уходит только с группой и делает сообщение тихим; профиль пушей говорит `caps`.
    func testOnlyAndCapsInRequests() {
        var message = OutgoingMessage(clientID: "k", contactID: GroupChat.key(group), text: "")
        message.only = ["bbb"]
        XCTAssertEqual(message.body["only"] as? [String], ["bbb"])
        XCTAssertEqual(message.body["silent"] as? Bool, true)
        var personal = OutgoingMessage(clientID: "k", contactID: "c1", text: "hi")
        personal.only = ["bbb"]
        XCTAssertNil(personal.body["only"])
        XCTAssertEqual(PushProfile.caps, ["group_call", "channels"])
    }

    // MARK: - Подтверждение передачи

    /// Та же учётка с другим номером, другой звонок и потеря членства сразу запрещают публикацию.
    func testMediaLeaseRejectsMissingEntryAndWrongRoomBeforePublishing() async {
        let backend = FakeBackend()
        let mine = ["a:1"]
        for current in [
            GroupCallInfo(id: callID, groupID: group, participants: ["a"], identities: ["a:2"]),
            GroupCallInfo(id: "other", groupID: group, participants: ["a"], identities: mine),
            GroupCallInfo(id: callID, groupID: "other", participants: ["a"], identities: mine),
            GroupCallInfo(id: callID, groupID: group, ended: true, participants: ["a"], identities: mine),
            nil,
        ] {
            backend.current = current
            var lost: [Bool] = []
            let lease = GroupCallMediaLease(backend: backend, groupID: group, callID: callID, identity: mine[0],
                                            onRoster: { _ in XCTFail("stale roster") }, onLoss: { lost.append($0) })
            let started = await lease.start()
            XCTAssertFalse(started)
            XCTAssertFalse(lease.valid)
            XCTAssertEqual(lost, [true])
        }
    }

    /// Зависший первый запрос не разрешает микрофон. Зависший повтор завершает уже начатую передачу.
    func testMediaLeaseExpiryDoesNotWaitForStuckRequestOrLateReply() async {
        for stuckFirst in [true, false] {
            let backend = FakeBackend()
            backend.current = GroupCallInfo(id: callID, groupID: group, participants: ["a"], identities: ["a:1"])
            let lost = expectation(description: "lease expired")
            var responses = 0
            var reply: CheckedContinuation<Void, Never>?
            backend.waitForReply = {
                if stuckFirst || responses > 0 { await withCheckedContinuation { reply = $0 } }
            }
            let lease = GroupCallMediaLease(backend: backend, groupID: group, callID: callID, identity: "a:1",
                                            interval: .milliseconds(10), lifetime: .milliseconds(200),
                                            onRoster: { _ in responses += 1 }, onLoss: { revoked in
                                                XCTAssertFalse(revoked)
                                                lost.fulfill()
                                            })
            let started = await lease.start()
            XCTAssertEqual(started, !stuckFirst)
            await fulfillment(of: [lost], timeout: 2)
            XCTAssertNotNil(reply)
            reply?.resume()
            await Task.yield()
            XCTAssertFalse(lease.valid)
            XCTAssertEqual(responses, stuckFirst ? 0 : 1)
        }
    }

    /// После временной ошибки следующий ответ подтверждает состав. Явный отказ не ждёт дедлайна.
    func testMediaLeaseContinuesAfterTemporaryFailureAndStopsOnDenial() async {
        let backend = FakeBackend()
        backend.current = GroupCallInfo(id: callID, groupID: group, participants: ["a"], identities: ["a:1"])
        var attempts = 0
        var accepted = 0
        backend.beforeReply = {
            attempts += 1
            switch attempts {
            case 2: backend.activeError = .network
            case 4: backend.activeError = GroupCallError(code: "http_403", status: 403)
            default: backend.activeError = nil
            }
        }
        let stopped = expectation(description: "revoked")
        let lease = GroupCallMediaLease(backend: backend, groupID: group, callID: callID, identity: "a:1",
                                        interval: .milliseconds(10), onRoster: { _ in accepted += 1 }, onLoss: { revoked in
                                            XCTAssertTrue(revoked)
                                            stopped.fulfill()
                                        })
        let started = await lease.start()
        XCTAssertTrue(started)
        await fulfillment(of: [stopped], timeout: 2)
        XCTAssertEqual(accepted, 2)
        XCTAssertFalse(lease.valid)
        backend.beforeReply = nil
    }

    /// Ответ, опередивший отзыв только началом запроса, не меняет ключ и не продлевает срок.
    func testStalePollAfterLeaveCannotAuthorizeOrExtendMedia() async {
        let backend = FakeBackend()
        backend.current = GroupCallInfo(id: callID, groupID: group, participants: ["a"], identities: ["a:1"])
        let expired = expectation(description: "expired")
        var accepted = 0
        let lease = GroupCallMediaLease(backend: backend, groupID: group, callID: callID, identity: "a:1",
                                        interval: .milliseconds(15), lifetime: .milliseconds(200),
                                        onRoster: { _ in accepted += 1 }, onLoss: { _ in expired.fulfill() })
        backend.beforeReply = { [weak lease] in
            if accepted > 0 { lease?.invalidateRequest() }
        }
        let started = await lease.start()
        XCTAssertTrue(started)
        await fulfillment(of: [expired], timeout: 2)
        XCTAssertEqual(accepted, 1)
        XCTAssertFalse(lease.valid)
    }

    // MARK: - Менеджер

    /// При недоступном сокете Inly достаточно причины отключения от LiveKit.
    func testLiveKitRevocationIsDistinctFromNetworkLoss() {
        XCTAssertEqual(GroupCallRoomEvents.disconnectEvent(for: .duplicateIdentity), .revoked)
        XCTAssertEqual(GroupCallRoomEvents.disconnectEvent(for: .participantRemoved), .revoked)
        XCTAssertEqual(GroupCallRoomEvents.disconnectEvent(for: .roomDeleted), .revoked)
        XCTAssertEqual(GroupCallRoomEvents.disconnectEvent(for: nil), .lost)
    }

    /// Отказ сервера: звонок кончился с кодом, комнаты нет, выход серверу не уходит.
    func testServerRefusalEndsWithCode() async {
        let backend = FakeBackend()
        let manager = GroupCallManager(backend: backend, keys: GroupCallKeyChannel())
        let ok = await manager.start(groupID: group, video: true)
        XCTAssertFalse(ok)
        XCTAssertEqual(manager.phase, .ended)
        XCTAssertEqual(manager.error, "group_call_full")
        XCTAssertNil(manager.room)
        XCTAssertEqual(backend.calls, ["start \(group) true"])
        manager.dismissEnded()
        XCTAssertEqual(manager.phase, .idle)
        XCTAssertNil(manager.error)
    }

    /// Кадры: звонок группы виден для баннера, конец убирает его и гасит звон; ответ на другом устройстве — тоже.
    func testFramesDriveBannerAndRingStop() async {
        let backend = FakeBackend()
        let manager = GroupCallManager(backend: backend, keys: GroupCallKeyChannel())
        var stops: [String] = []
        manager.onRingStop = { id, reason in stops.append("\(id) \(reason.rawValue)") }
        let call = GroupCallInfo(id: callID, groupID: group, participants: ["a", "b"])
        manager.onCall(call)
        XCTAssertEqual(manager.active[group], call)
        manager.onEnded(groupID: group, callID: callID)
        XCTAssertNil(manager.active[group])
        manager.onAnsweredElsewhere(callID: "x")
        await manager.decline(callID: "y")
        XCTAssertEqual(stops, ["\(callID) ring_timeout", "x answered_elsewhere", "y declined"])
        XCTAssertEqual(backend.calls, ["decline y"])
        // Звонок с `ended_at` в кадре — как конец.
        manager.onCall(call)
        manager.onCall(GroupCallInfo(id: callID, groupID: group, ended: true))
        XCTAssertNil(manager.active[group])
        // Баннер по запросу при открытии чата.
        backend.current = call
        await manager.refreshActive(groupID: group)
        XCTAssertEqual(manager.active[group], call)
        backend.current = nil
        backend.activeError = .network
        await manager.refreshActive(groupID: group)
        XCTAssertEqual(manager.active[group], call)
        backend.activeError = nil
        await manager.refreshActive(groupID: group)
        XCTAssertNil(manager.active[group])
    }

    /// Потеря доступа к группе убирает комнату даже без кадра завершения, остальные группы не затрагивает.
    func testRefreshClearsOnlyGroupWithoutAccess() async {
        let backend = FakeBackend()
        let manager = GroupCallManager(backend: backend, keys: GroupCallKeyChannel())
        let other = GroupCallInfo(id: "other-call", groupID: "other")
        manager.onCall(other)
        for code in ["group_not_found", "group_forbidden"] {
            manager.onCall(GroupCallInfo(id: callID, groupID: group))
            backend.activeError = GroupCallError(code: code)
            await manager.refreshActive(groupID: group)
            XCTAssertNil(manager.active[group])
            XCTAssertEqual(manager.active["other"], other)
        }
    }

    /// Конец во время запроса билета: старый ответ не открывает комнату и не возобновляет публикацию.
    func testRevocationRacingStartAndJoinRejectsLateTicket() async {
        let backend = FakeBackend()
        let manager = GroupCallManager(backend: backend, keys: GroupCallKeyChannel())
        let info = GroupCallInfo(id: callID, groupID: group)
        backend.ticket = GroupCallJoin(call: info, url: "ws://127.0.0.1:1", identity: "a:1")
        backend.beforeReply = { [weak manager] in manager?.onEnded(groupID: info.groupID, callID: info.id) }
        manager.onJournal = { _ in XCTFail("no live call") }
        for start in [true, false] {
            manager.onCall(info)
            let ok = start ? await manager.start(groupID: group, video: false) : await manager.join(callID: callID, video: false)
            XCTAssertFalse(ok)
            XCTAssertEqual(manager.phase, .ended)
            XCTAssertEqual(manager.error, GroupCallManager.endedError)
            XCTAssertNil(manager.active[group])
            XCTAssertNil(manager.room)
            XCTAssertFalse(manager.micOn || manager.cameraOn)
            XCTAssertFalse(GroupCallViewModel(manager: manager).isPresented)
        }
        XCTAssertEqual(backend.calls, ["start \(group) false", "join \(callID)"])
    }

    /// При пустой плашке её состояние до и после конца одинаково. Поздний GET не должен воскресить звонок.
    func testRevocationBeforeActiveReplyDoesNotHideNewRoomOrLaterReadmission() async {
        let backend = FakeBackend()
        let manager = GroupCallManager(backend: backend, keys: GroupCallKeyChannel())
        let previous = GroupCallInfo(id: callID, groupID: group)
        backend.beforeReply = { [weak manager] in manager?.onEnded(groupID: previous.groupID, callID: previous.id) }
        backend.current = previous
        await manager.refreshActive(groupID: group)
        XCTAssertNil(manager.active[group])
        let next = GroupCallInfo(id: "new", groupID: group)
        backend.current = next
        await manager.refreshActive(groupID: group)
        XCTAssertEqual(manager.active[group], next)
        backend.beforeReply = nil
        backend.current = previous
        await manager.refreshActive(groupID: group)
        XCTAssertEqual(manager.active[group], previous)
    }

    /// Между запросом и ответом участник вышел и вернулся. Сравнения старого и нового состава недостаточно.
    func testStaleRefreshCannotOverrideLeaveAndRejoinFrames() async {
        let backend = FakeBackend()
        let manager = GroupCallManager(backend: backend, keys: GroupCallKeyChannel())
        let both = GroupCallInfo(id: callID, groupID: group, participants: ["a", "b"])
        let one = GroupCallInfo(id: callID, groupID: group, participants: ["a"])
        manager.onCall(both)
        backend.current = one
        backend.beforeReply = { [weak manager] in
            manager?.onCall(one)
            manager?.onCall(both)
        }
        await manager.refreshActive(groupID: group)
        XCTAssertEqual(manager.active[group], both)
    }

    /// Ключ звонка, в который ещё не вошёл, не принимается; выход без звонка серверу не уходит.
    func testKeysAndLeaveOutsideCallAreIgnored() async {
        let backend = FakeBackend()
        let keys = GroupCallKeyChannel()
        let manager = GroupCallManager(backend: backend, keys: keys)
        keys.receive(GroupCallKey(groupID: group, callID: callID, fromMember: "b", identity: "b:1", key: Data(count: 32), index: 0))
        await manager.leave()
        XCTAssertEqual(manager.phase, .idle)
        XCTAssertEqual(backend.calls, [])
    }

    // MARK: - Звон

    /// Отзыв доступа до ответа гасит CallKit ровно один раз и без ложного пропуска.
    func testRevocationCancelsRingingWithoutMissedEntry() {
        let backend = FakeBackend()
        let manager = GroupCallManager(backend: backend, keys: GroupCallKeyChannel())
        let system = FakeCallSystemUI()
        let ringer = GroupCallRinger(manager: manager, backend: backend, callKit: { system })
        let push = GroupCallIncomingPush(callID: callID, groupID: group)
        ringer.onJournal = { _ in XCTFail("revoked group marked missed") }
        ringer.incoming(push) {}
        manager.onAnsweredElsewhere(callID: callID)
        manager.onEnded(groupID: group, callID: callID)
        XCTAssertEqual(system.ids, [push.uuid, push.uuid])
        XCTAssertEqual(system.events.last, "ended \(CallEndReason.answeredElsewhere.rawValue)")
    }

    /// Плашка до тайм-аута отвечает на существующий вызов, не начинает второй и не оставляет пропущенного.
    func testBannerWhileRingingRequestsAnswer() async {
        let backend = FakeBackend()
        let manager = GroupCallManager(backend: backend, keys: GroupCallKeyChannel())
        let system = FakeCallSystemUI()
        let ringer = GroupCallRinger(manager: manager, backend: backend, callKit: { system })
        let push = GroupCallIncomingPush(callID: callID, groupID: group)
        ringer.onJournal = { _ in XCTFail("answered call marked missed") }
        ringer.incoming(push) {}
        let accepted = await ringer.join(callID: callID, groupID: group, video: false)
        XCTAssertTrue(accepted)
        XCTAssertEqual(system.events.last, "answer")
        XCTAssertEqual(system.ids, [push.uuid, push.uuid])
        XCTAssertTrue(backend.calls.isEmpty)
        _ = await ringer.groupAnswer(id: push.uuid)?.value
        XCTAssertEqual(backend.calls, ["join \(callID)"])
        ringer.stopRing(callID: callID, reason: .ringTimeout)
    }

    /// Ответ занял попытку ещё до первого await. Отбой до запуска задачи отменяет вход.
    func testAnswerEndedBeforeJoinCannotStartMedia() async throws {
        let backend = FakeBackend()
        let manager = GroupCallManager(backend: backend, keys: GroupCallKeyChannel())
        let system = FakeCallSystemUI()
        let ringer = GroupCallRinger(manager: manager, backend: backend, callKit: { system })
        let push = GroupCallIncomingPush(callID: callID, groupID: group)
        ringer.incoming(push) {}
        let answer = try XCTUnwrap(ringer.groupAnswer(id: push.uuid))
        ringer.groupAudioActivated()
        XCTAssertNil(ringer.groupAnswer(id: push.uuid))
        ringer.groupEnd(id: push.uuid)
        let joined = await answer.value
        XCTAssertFalse(joined)
        XCTAssertTrue(backend.calls.isEmpty)
        XCTAssertFalse(manager.busy)
    }

    /// Колбэк до билета ждёт допуска. Повторный запуск и удержание не отменяют выбор микрофона.
    func testEarlyCallKitActivationWaitsForAdmissionAndRespectsMute() {
        let audio = GroupCallSystemAudio(id: UUID())
        var events: [Bool] = []
        audio.setActive(true)
        audio.microphoneRequested = false
        audio.ready { events.append($0) }
        audio.setActive(true)
        XCTAssertEqual(events, [true])
        audio.setActive(false)
        audio.setActive(true)
        XCTAssertFalse(audio.microphoneRequested)
        audio.end()
        audio.setActive(true)
        XCTAssertEqual(events, [true, false, true, false])
    }

    /// Система успела забрать звук до получения билета. Ждём новую активацию.
    func testDeactivationDuringJoinAndWarmReentry() {
        let id = UUID()
        let first = GroupCallSystemAudio(id: id)
        var events: [Bool] = []
        first.setActive(true)
        first.setActive(false)
        first.ready { events.append($0) }
        XCTAssertTrue(events.isEmpty)
        first.setActive(true)
        first.end()
        let next = GroupCallSystemAudio(id: id)
        next.ready { events.append($0) }
        first.setActive(true)
        XCTAssertEqual(events, [true, false])
        next.setActive(true)
        XCTAssertEqual(events, [true, false, true])
    }

    /// После отказа или сброса запоздалый допуск уже не запускает движок.
    func testEndedAudioIgnoresDelayedAdmission() {
        let audio = GroupCallSystemAudio(id: UUID())
        audio.setActive(true)
        audio.end()
        audio.ready { _ in XCTFail("ended call enabled audio") }
        XCTAssertFalse(audio.active)
    }

    /// Плашка после тайм-аута: новый UUID для CallKit, тот же id комнаты для сервера.
    func testBannerAfterTimeoutStartsFreshSystemCall() async {
        let backend = FakeBackend()
        let manager = GroupCallManager(backend: backend, keys: GroupCallKeyChannel())
        let system = FakeCallSystemUI()
        let ringer = GroupCallRinger(manager: manager, backend: backend, callKit: { system })
        let push = GroupCallIncomingPush(callID: callID, groupID: group)
        var journal: [RecentCall] = []
        ringer.onJournal = { journal.append($0) }
        ringer.incoming(push) {}
        ringer.stopRing(callID: callID, reason: .ringTimeout)
        XCTAssertEqual(journal.map(\.id), [callID])
        _ = await ringer.join(callID: callID, groupID: group, video: false)
        XCTAssertTrue(system.events.contains { $0.hasPrefix("outgoing ") })
        XCTAssertNotEqual(system.ids.last, push.uuid)
        XCTAssertEqual(backend.calls, ["join \(callID)"])
    }

    /// Без CallKit: старт идёт прямо в менеджер; погасить незвонящий звон — ничего не происходит.
    func testRingerWithoutCallKit() async {
        let backend = FakeBackend()
        let manager = GroupCallManager(backend: backend, keys: GroupCallKeyChannel())
        let ringer = GroupCallRinger(manager: manager, backend: backend, callKit: { nil })
        var journal: [RecentCall] = []
        ringer.onJournal = { journal.append($0) }
        let ok = await ringer.start(groupID: group, video: false)
        XCTAssertFalse(ok)
        XCTAssertEqual(backend.calls, ["start \(group) false"])
        ringer.stopRing(callID: callID, reason: .ringTimeout)
        var completed = false
        ringer.incoming(GroupCallIncomingPush(callID: callID, groupID: group)) { completed = true }
        XCTAssertTrue(completed)
        XCTAssertEqual(journal, [])
    }
}
