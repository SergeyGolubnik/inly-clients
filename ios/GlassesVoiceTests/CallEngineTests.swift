//
//  CallEngineTests.swift
//  Inly · Тесты звонков
//
//  Что делает: движок звонка на фейках — ответ у вызываемого (сигналинг, звук после ответа, конец по сигналу сервера),
//  отказы до набора (микрофон, баланс), переподключение при обрыве и конец по отказу сервера.
//  Зачем: план «Общение», фаза 2, §11: деньги только у звонящего и только на сервере; ничего не течёт после конца.
//  Связи: CallEngine, FakeCallBackend, FakeCallTransport, FakeCallAudio, PreviewMicrophonePermission.
//

import XCTest
@testable import GlassesVoice

/// Тесты движка звонка.
@MainActor
final class CallEngineTests: XCTestCase {
    /// Сервер звонков.
    private var backend: FakeCallBackend!
    /// Звук.
    private var audio: FakeCallAudio!
    /// Сокет реле.
    private var transport: FakeCallTransport!
    /// Свежие фейки.
    override func setUp() async throws {
        backend = FakeCallBackend()
        audio = FakeCallAudio()
        transport = FakeCallTransport()
    }

    /// Движок на фейках; `microphone` — разрешение на микрофон.
    private func makeEngine(microphone: Bool = true) -> CallEngine {
        CallEngine(backend: backend, audio: audio, microphone: PreviewMicrophonePermission(granted: microphone),
                   makeSignal: { [unowned self] in CallSignalClient(transport: self.transport, delays: [0], grace: 30) })
    }

    /// Даёт отработать задачам главного актора.
    private func settle() async {
        for _ in 0..<30 { await Task.yield() }
    }

    /// Вызываемый: сигналинг подключён с токеном устройства, звук запускается после ответа, конец по сигналу сервера
    /// закрывает сокет и звук.
    func testCalleeStartsAudioAndEndBySignal() async {
        let engine = makeEngine()
        await engine.answer(callID: backend.ticket.callID, role: .callee)
        XCTAssertEqual(backend.actions, ["answer \(backend.ticket.callID)"])
        XCTAssertEqual(transport.connects.first?.token, "device-token")
        XCTAssertEqual(engine.phase, .ringing)
        transport.open()
        transport.deliver(["type": "state", "state": "active", "answered_at": 1_790_000_000])
        XCTAssertEqual(engine.phase, .active)
        XCTAssertTrue(audio.isRunning)
        transport.deliver(["type": "state", "state": "ended", "reason": "hangup_caller"])
        XCTAssertEqual(engine.phase, .ended(.hangupCaller))
        XCTAssertFalse(audio.isRunning)
        XCTAssertTrue(transport.closed)
        await settle()
    }


    /// Отказы до набора: нет микрофона — звонок не создаётся; сервер отказал — звонка нет.
    func testRefusalsBeforeDialing() async {
        let silent = makeEngine(microphone: false)
        await silent.call(CallRequest(target: .contact(id: "c1")))
        XCTAssertEqual(silent.lastFailure, .microphoneDenied)
        XCTAssertEqual(silent.phase, .ended(.error))
        XCTAssertTrue(backend.requests.isEmpty)
        backend.createFailure = .busy
        let busy = makeEngine()
        await busy.call(CallRequest(target: .link(code: nil)))
        XCTAssertEqual(busy.lastFailure, .busy)
        XCTAssertFalse(busy.isActive)
    }

    /// Реле отказало (звонок уже закончен) — конец; обрыв сети в разговоре — «связь восстанавливается».
    func testRelayRefusalAndReconnect() async {
        let engine = makeEngine()
        await engine.call(CallRequest(target: .link(code: nil)))
        transport.open()
        transport.deliver(["type": "state", "state": "active"])
        transport.drop(code: 1006)
        XCTAssertEqual(engine.phase, .reconnecting)
        await settle()
        transport.open()
        XCTAssertEqual(engine.phase, .active)
        transport.drop(code: 4004, reason: "call_ended")
        XCTAssertEqual(engine.phase, .ended(.error))
        XCTAssertFalse(audio.isRunning)
    }

    /// Сокет закрылся раньше последнего `state` (ERR-0203): пока связь восстанавливается, движок спрашивает сервер и
    /// заканчивает звонок по его причине, не дожидаясь 30 с попыток.
    func testLostFinalStateIsRecoveredFromTheServer() async throws {
        let engine = makeEngine()
        await engine.answer(callID: backend.ticket.callID, role: .calleeByLink)
        transport.open()
        transport.deliver(["type": "state", "state": "active"])
        XCTAssertEqual(engine.phase, .active)
        backend.callStates[backend.ticket.callID] = CallServerState(state: "ended", reason: "hangup_caller")
        transport.drop(code: 1006)
        XCTAssertEqual(engine.phase, .reconnecting)
        for _ in 0..<60 where engine.phase == .reconnecting { try await Task.sleep(nanoseconds: 50_000_000) }
        XCTAssertEqual(engine.phase, .ended(.hangupCaller))
    }

    /// Журнал звонков на iPhone (ADR-051): конец звонка отдаёт запись; отказ до создания звонка — без записи.
    func testJournalRecordsEndedCalls() async {
        var journal: [RecentCall] = []
        let contact = makeEngine()
        contact.onCallEnded = { journal.append($0) }
        await contact.call(CallRequest(target: .contact(id: "c1")))
        contact.hangUp()
        XCTAssertEqual(journal.count, 1)
        XCTAssertEqual(journal.first?.id, backend.ticket.callID)
        XCTAssertEqual(journal.first?.contactID, "c1")
        XCTAssertEqual(journal.first?.outgoing, true)
        XCTAssertEqual(journal.first?.viaLink, false)
        XCTAssertNil(journal.first?.answeredAt, "не дозвонились")
        XCTAssertEqual(journal.first?.endReason, .cancelled)
        let silent = makeEngine(microphone: false)
        silent.onCallEnded = { journal.append($0) }
        await silent.call(CallRequest(target: .link(code: nil)))
        XCTAssertEqual(journal.count, 1, "звонок не создан — в журнал не пишется")
        await settle()
    }

    /// С2 · Отклонение, отмена до ответа и «занято»: сервер узнаёт, экран показывает итог, звонок не висит (H-0043).
    func test_С2_DeclineCancelAndBusy() async {
        // Отклонить звонок по ссылке.
        let declined = makeEngine()
        await declined.decline(callID: backend.ticket.callID)
        XCTAssertEqual(backend.actions, ["decline \(backend.ticket.callID)"], "сервер знает об отказе")
        // Отмена до ответа: сервер получает отбой, экран — «отменён».
        let cancelled = makeEngine()
        await cancelled.call(CallRequest(target: .contact(id: "c1")))
        XCTAssertEqual(cancelled.phase, .ringing)
        cancelled.hangUp()
        XCTAssertEqual(cancelled.phase, .ended(.cancelled))
        XCTAssertFalse(cancelled.isActive, "звук и сокет закрыты")
        await settle()
        XCTAssertTrue(backend.actions.contains("hangup \(backend.ticket.callID)"), "отмена доходит до сервера")
        // Занято: звонка нет, причина — «занято» (журнал звонков ведёт сервер).
        backend.createFailure = .busy
        let busy = makeEngine()
        await busy.call(CallRequest(target: .contact(id: "c1")))
        XCTAssertEqual(busy.lastFailure, .busy)
        XCTAssertEqual(busy.lastFailure?.displayText, L10n.Call.endedBusy)
        XCTAssertFalse(busy.isActive)
        XCTAssertTrue(backend.requests.count >= 1)
    }

}
