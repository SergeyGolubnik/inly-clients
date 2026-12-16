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
        /// Запрос активной комнаты завершится с ошибкой сети.
        var activeUnavailable = false
        /// Вызовы по порядку.
        private(set) var calls: [String] = []

        /// Старт: билет или отказ.
        func start(groupID: String, clientID: String, video: Bool) async throws -> GroupCallJoin {
            calls.append("start \(groupID) \(video)")
            guard let ticket else { throw failure }
            return ticket
        }

        /// Вход: билет или отказ.
        func join(callID: String) async throws -> GroupCallJoin {
            calls.append("join \(callID)")
            guard let ticket else { throw failure }
            return ticket
        }

        /// Отказ.
        func decline(callID: String) async { calls.append("decline \(callID)") }

        /// Выход.
        func leave(callID: String) async { calls.append("leave \(callID)") }

        /// Идущий звонок.
        func active(groupID: String) async throws -> GroupCallInfo? {
            if activeUnavailable { throw GroupCallError.network }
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
        XCTAssertEqual(GroupCallKeyRing.recipients(["bbb:1", "AAA:2", "bbb:3", "ccc:1"], me: "aaa:1"), ["bbb", "ccc"])
        XCTAssertEqual(groupCallMember("BBB:7"), "bbb")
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
                     "ended_at": NSNull(), "participants": ["A1", "B2"], "max_participants": 6],
            "lk_url": "wss://inly.chat/lk", "token": "jwt", "identity": "B2:1",
            "ice_servers": [["urls": ["turns:turn.inly.chat:443?transport=tcp"], "username": "u", "credential": "c"]], "ttl_s": 3600,
        ]
        let join = try XCTUnwrap(GroupCallJoin(json: json))
        XCTAssertEqual(join.call.id, callID)
        XCTAssertTrue(join.call.video)
        XCTAssertFalse(join.call.ended)
        XCTAssertEqual(join.call.participants, ["a1", "b2"])
        XCTAssertEqual(join.identity, "b2:1")
        XCTAssertEqual(join.iceServers, [VideoIceConfig.Server(urls: ["turns:turn.inly.chat:443?transport=tcp"], username: "u", credential: "c")])
        XCTAssertNil(GroupCallJoin(json: ["lk_url": "x"]))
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
                                                "call": ["id": callID, "group_id": group, "kind": "audio", "participants": ["a"]]])
        XCTAssertEqual(started, .groupCall(GroupCallInfo(id: callID, groupID: group, participants: ["a"])))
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

    // MARK: - Менеджер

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
        backend.activeUnavailable = true
        await manager.refreshActive(groupID: group)
        XCTAssertEqual(manager.active[group], call)
        backend.activeUnavailable = false
        await manager.refreshActive(groupID: group)
        XCTAssertNil(manager.active[group])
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
        _ = await ringer.groupAnswer(id: push.uuid)
        XCTAssertEqual(backend.calls, ["join \(callID)"])
        ringer.stopRing(callID: callID, reason: .ringTimeout)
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
