//
//  CallEngineSystemTests.swift
//  Inly · Тесты звонков
//
//  Что делает: движок звонка под CallKit на фейке системы — исходящий через систему (имя, соединение, разговор),
//  звук только после включения сессии системой и с `sessionOwnedBySystem`, «Завершить» в приложении — запрос системе,
//  конец собеседником — сообщение с причиной; VoIP-пуш — сразу в систему (и при идущем звонке — «занято», и без звонка
//  в теле), ответ и отказ с системного экрана, звонящий передумал до ответа, удержание, звук с системного экрана, отказ
//  микрофона при ответе, выбор звука и маршрут при старте; без CallKit — как в TF-1.
//  Зачем: план «Общение», фаза 5 (§4.3, §11): под флагом ни одного `setActive` из звука звонка, двойного завершения нет.
//  Связи: CallEngine (+System, +Incoming, +Media), FakeCallSystemUI, FakeCallBackend, FakeCallTransport, FakeCallAudio.
//

import XCTest
@testable import GlassesVoice

/// Тесты движка звонка под CallKit.
@MainActor
final class CallEngineSystemTests: XCTestCase {
    /// Сервер звонков.
    private var backend: FakeCallBackend!
    /// Звук.
    private var audio: FakeCallAudio!
    /// Сокет реле.
    private var transport: FakeCallTransport!
    /// Системный звонок.
    private var system: FakeCallSystemUI!
    /// CallKit включён правилом.
    private var systemEnabled = true
    /// Id входящего.
    private let incomingID = "aaaaaaaa-bbbb-4ccc-8ddd-eeeeeeeeeeee"

    /// Свежие фейки.
    override func setUp() async throws {
        backend = FakeCallBackend()
        audio = FakeCallAudio()
        transport = FakeCallTransport()
        system = FakeCallSystemUI()
        systemEnabled = true
    }

    /// Движок под фейком системы; метка контакта «c1» — «Аня»; гарнитур нет.
    private func makeEngine(microphone: Bool = true) -> CallEngine {
        let engine = CallEngine(backend: backend, audio: audio, microphone: PreviewMicrophonePermission(granted: microphone),
                                makeSignal: { [unowned self] in CallSignalClient(transport: self.transport, delays: [0], grace: 30) })
        engine.attachSystemUI(system, enabled: { [unowned self] in self.systemEnabled })
        engine.contactLabel = { $0 == "c1" ? "Аня" : nil }
        engine.audioInputs = { [] }
        engine.readRoute = { .receiver }
        return engine
    }

    /// Даёт отработать задачам главного актора.
    private func settle() async {
        for _ in 0..<30 { await Task.yield() }
    }

    /// Пуш входящего от контакта «c1».
    private func push() -> CallIncomingPush {
        CallIncomingPush(callID: incomingID, contactID: "c1")
    }

    /// Исходящий контакту под CallKit: система знает имя, соединение и разговор; звук — только после `didActivate`,
    /// сессией владеет система; «Завершить» в приложении — запрос системе, а не «конец по причине».
    func testOutgoingGoesThroughTheSystemAndWaitsForItsAudioSession() async {
        let engine = makeEngine()
        await engine.call(CallRequest(target: .contact(id: "c1")))
        XCTAssertEqual(system.events, ["outgoing Аня", "connecting"])
        transport.open()
        transport.deliver(["type": "state", "state": "active", "answered_at": 1_790_000_000])
        XCTAssertEqual(engine.phase, .active)
        XCTAssertEqual(system.events.last, "connected")
        XCTAssertFalse(audio.isRunning, "звук ждёт, пока система включит аудиосессию")
        engine.systemAudioActivated()
        XCTAssertTrue(audio.isRunning)
        XCTAssertEqual(audio.startedOwnedBySystem, true, "звук звонка не трогает setActive под CallKit")
        XCTAssertEqual(audio.routes.last, .receiver, "без гарнитуры — у уха")
        XCTAssertTrue(engine.handledBySystem)
        engine.hangUp()
        XCTAssertEqual(system.events.last, "end request")
        XCTAssertEqual(Set(system.ids).count, 1, "один id звонка в системе")
        XCTAssertFalse(audio.isRunning)
        XCTAssertFalse(engine.handledBySystem)
    }

    /// Собеседник положил — системе «конец» с причиной; CallKit выключен правилом или отказал — звонок идёт без него.
    func testRemoteEndIsReportedAndCallsWorkWithoutTheSystem() async {
        let engine = makeEngine()
        await engine.call(CallRequest(target: .contact(id: "c1")))
        transport.open()
        transport.deliver(["type": "state", "state": "ended", "reason": "hangup_callee"])
        XCTAssertEqual(system.events.last, "ended hangup_callee")

        systemEnabled = false
        await engine.call(CallRequest(target: .contact(id: "c1")))
        XCTAssertEqual(system.events.count, 3, "выключен — система не участвует")
        XCTAssertFalse(engine.usesSystemUI)
        transport.open()
        transport.deliver(["type": "state", "state": "active"])
        XCTAssertTrue(audio.isRunning, "без CallKit звук сразу")
        XCTAssertEqual(audio.startedOwnedBySystem, false)
        engine.hangUp()

        systemEnabled = true
        system.refusesOutgoing = true
        await engine.call(CallRequest(target: .contact(id: "c1")))
        XCTAssertEqual(engine.phase, .ringing, "отказ системы не мешает звонку")
        XCTAssertFalse(engine.usesSystemUI)
    }

    /// VoIP-пуш: система узнаёт о звонке сразу (имя — из метки), завершение PushKit вызвано; «Ответить» в системе —
    /// ответ серверу; звук после `didActivate`; «Завершить» системой — отбой без повторного запроса системе.
    func testVoIPPushReportsAtOnceAndAnswersFromTheSystem() async {
        let engine = makeEngine()
        // Завершение PushKit вызвано.
        var completed = false
        engine.receiveVoIP(push(), completion: { completed = true })
        XCTAssertEqual(system.events, ["incoming Аня"], "до первого await — иначе iOS завершит приложение")
        XCTAssertTrue(completed)
        XCTAssertEqual(engine.phase, .incoming)
        XCTAssertEqual(engine.peerContactID, "c1")
        let answered = await engine.systemAnswer(id: UUID(uuidString: incomingID)!)
        XCTAssertTrue(answered)
        XCTAssertEqual(backend.actions, ["answer \(incomingID)"])
        transport.open()
        transport.deliver(["type": "state", "state": "active"])
        XCTAssertFalse(audio.isRunning)
        engine.systemAudioActivated()
        XCTAssertTrue(audio.isRunning)
        engine.systemEnd(id: UUID(uuidString: incomingID)!)
        XCTAssertEqual(engine.phase, .ended(.hangupCallee))
        XCTAssertTrue(transport.commandTypes.contains("hangup"))
    }

    /// Пуш во время звонка — «занято»; пуш без звонка — система всё равно получает звонок и тут же его конец.
    func testVoIPPushDuringACallIsBusyAndAnEmptyPushStillReportsACall() async {
        let engine = makeEngine()
        await engine.call(CallRequest(target: .contact(id: "c1")))
        engine.receiveVoIP(push(), completion: {})
        XCTAssertEqual(Array(system.events.suffix(2)), ["incoming Аня", "ended busy"])
        await settle()
        XCTAssertTrue(backend.actions.contains("decline \(incomingID)"))
        XCTAssertEqual(engine.phase, .ringing, "идущий звонок не тронут")

        let idle = makeEngine()
        idle.receiveVoIP(nil, completion: {})
        XCTAssertEqual(Array(system.events.suffix(2)), ["incoming Inly", "ended error"])
    }

    /// Отклонил на системном экране — сервер `decline`, без экрана конца; звонящий передумал — система узнаёт, экрана нет.
    func testDeclineAndCallerCancelLeaveNoEndedScreen() async throws {
        let engine = makeEngine()
        engine.receiveVoIP(push(), completion: {})
        XCTAssertEqual(system.events.last, "incoming Аня")
        engine.systemEnd(id: UUID(uuidString: incomingID)!)
        await settle()
        XCTAssertEqual(engine.phase, .idle)
        XCTAssertEqual(backend.actions, ["decline \(incomingID)"])

        backend.callStates[incomingID] = CallServerState(state: "ended", reason: "cancelled")
        engine.receiveVoIP(push(), completion: {})
        for _ in 0..<60 where engine.phase == .incoming { try await Task.sleep(nanoseconds: 50_000_000) }
        XCTAssertEqual(engine.phase, .idle)
        XCTAssertEqual(system.events.last, "ended cancelled")
    }

    /// Система не показала входящий (не беспокоить) — отказ серверу сразу; без доступа к микрофону — отказ и уведомление.
    func testRefusedIncomingAndMicrophoneDenied() async {
        system.refusesIncoming = true
        let engine = makeEngine()
        engine.receiveVoIP(push(), completion: {})
        await settle()
        XCTAssertEqual(engine.phase, .idle)
        XCTAssertTrue(backend.actions.contains("decline \(incomingID)"))

        system.refusesIncoming = false
        let deaf = makeEngine(microphone: false)
        // Уведомление «Разрешите микрофон…» показано.
        var notified = false
        deaf.notifyMicrophoneDenied = { notified = true }
        deaf.receiveVoIP(push(), completion: {})
        let answered = await deaf.systemAnswer(id: UUID(uuidString: incomingID)!)
        XCTAssertFalse(answered)
        XCTAssertTrue(notified)
        XCTAssertEqual(deaf.lastFailure, .microphoneDenied)
        // Роль остаётся «вызываемый»: экран конца говорит «чтобы отвечать на звонки» (Ф8 19.10).
        XCTAssertEqual(deaf.role, .callee)
    }

    /// Разрешение микрофона не спрашивали, ответ из CallKit в фоне: запрос не показывается — сразу отказ, без зависания (C-0012).
    func testAnswerInBackgroundWithoutMicrophoneFailsFast() async {
        let mic = UnaskedMicrophone()
        let engine = CallEngine(backend: backend, audio: audio, microphone: mic,
                                makeSignal: { [unowned self] in CallSignalClient(transport: self.transport, delays: [0], grace: 30) })
        engine.attachSystemUI(system, enabled: { [unowned self] in self.systemEnabled })
        engine.canAskMicrophone = { false }
        var notified = false
        engine.notifyMicrophoneDenied = { notified = true }
        engine.receiveVoIP(push(), completion: {})
        let answered = await engine.systemAnswer(id: UUID(uuidString: incomingID)!)
        XCTAssertFalse(answered)
        XCTAssertFalse(mic.asked)
        XCTAssertTrue(notified)
        XCTAssertEqual(engine.lastFailure, .microphoneDenied)
        XCTAssertTrue(backend.actions.contains("decline \(incomingID)"))
    }

    /// Трубку положили, пока ответ шёл на сервер: отказ уходит сразу, дошедший ответ закрывается, экрана ошибки нет
    /// (Ф8 19.10: на iPhone 14 звонящий слышал гудки 11–18 с).
    func testHangUpWhileAnsweringTellsTheServer() async {
        let engine = makeEngine()
        backend.whileAnswering = { engine.systemEnd(id: UUID(uuidString: self.incomingID)!) }
        engine.receiveVoIP(push(), completion: {})
        let answered = await engine.systemAnswer(id: UUID(uuidString: incomingID)!)
        await settle()
        XCTAssertFalse(answered)
        XCTAssertTrue(backend.actions.contains("decline \(incomingID)"))
        XCTAssertTrue(backend.actions.contains("hangup \(incomingID)"))
        XCTAssertNil(engine.lastFailure)
        XCTAssertFalse(engine.phase.isLive)
    }

    /// Удержание (входящий сотовый): собеседнику — hold, звук — стоп; «Продолжить» — просьба системе; возврат — resume и
    /// звук снова (сессия включена).
    /// «Звук выкл.» с системного экрана и из приложения — один и тот же флаг; из приложения — ещё и запрос системе.
    func testHoldAndMuteFromTheSystem() async {
        let engine = makeEngine()
        await engine.call(CallRequest(target: .contact(id: "c1")))
        transport.open()
        transport.deliver(["type": "state", "state": "active"])
        engine.systemAudioActivated()
        let id = try! XCTUnwrap(system.ids.last)
        engine.systemHold(id: id, onHold: true)
        XCTAssertTrue(engine.isOnHold)
        XCTAssertFalse(audio.isRunning)
        XCTAssertTrue(transport.commandTypes.contains("hold"))
        // «Продолжить» в приложении: просьба системе, звук — только после её ответа (12.10: сама iOS не снимает удержание).
        engine.resumeFromHold()
        XCTAssertEqual(system.events.last, "hold off")
        XCTAssertTrue(engine.isOnHold)
        engine.systemHold(id: id, onHold: false)
        XCTAssertTrue(audio.isRunning)
        XCTAssertTrue(transport.commandTypes.contains("resume"))
        engine.systemMute(id: id, muted: true)
        XCTAssertTrue(engine.isMuted)
        XCTAssertNotEqual(system.events.last, "mute on", "с системного экрана — без встречного запроса")
        engine.setMuted(false)
        XCTAssertEqual(system.events.last, "mute off")
    }

    /// После удержания iOS 26 не присылает `didActivate` (12.10): через секунду приложение включает звук само.
    func testResumeWithoutSystemActivationStartsAudioItself() async throws {
        let engine = makeEngine()
        await engine.call(CallRequest(target: .contact(id: "c1")))
        transport.open()
        transport.deliver(["type": "state", "state": "active"])
        engine.systemAudioActivated()
        let id = try XCTUnwrap(system.ids.last)
        engine.systemHold(id: id, onHold: true)
        engine.systemAudioDeactivated()
        engine.systemHold(id: id, onHold: false)
        XCTAssertFalse(audio.isRunning, "сначала ждём систему")
        try await Task.sleep(nanoseconds: CallTuning.holdResumeFallbackNs + 300_000_000)
        XCTAssertTrue(audio.isRunning)
        XCTAssertEqual(audio.startedOwnedBySystem, false, "сессию включает само приложение")
    }

    /// Ответ по ссылке в приложении под CallKit: система знает звонок с именем из ссылки и «разговор начался».
    func testAnswerByLinkIsVisibleToTheSystem() async {
        let engine = makeEngine()
        await engine.answer(callID: incomingID, role: .calleeByLink, peerName: "Аня")
        XCTAssertEqual(system.events, ["outgoing Аня"])
        XCTAssertEqual(engine.linkCallerName, "Аня", "экран звонка показывает имя из ссылки (TF-3, 13.10)")
        XCTAssertEqual(backend.actions, ["answer \(incomingID)"])
        transport.open()
        transport.deliver(["type": "state", "state": "active"])
        XCTAssertEqual(system.events.last, "connected")
        engine.systemAudioActivated()
        XCTAssertTrue(audio.isRunning)
    }

    /// Выбор звука: звуку звонка — без смены режима, текущий маршрут — на экран; при старте гарнитура важнее «у уха»,
    /// а без гарнитуры — настройка «Начинать на динамике».
    func testRouteSelectionAndAutomaticRoute() async {
        systemEnabled = false
        let engine = makeEngine()
        engine.audioInputs = { [AudioPortSnapshot(type: .bluetoothHFP, name: "RB Meta 00BH", uid: "glasses")] }
        await engine.call(CallRequest(target: .contact(id: "c1")))
        transport.open()
        transport.deliver(["type": "state", "state": "active"])
        XCTAssertEqual(audio.routes.last, .port(uid: "glasses"))
        XCTAssertEqual(engine.currentRoute, .port(uid: "glasses"))
        engine.selectRoute(.speaker)
        XCTAssertEqual(audio.selectedRoutes, [.speaker])
        XCTAssertEqual(engine.currentRoute, .speaker)
        engine.hangUp()

        engine.audioInputs = { [] }
        engine.startsOnSpeaker = { true }
        await engine.call(CallRequest(target: .contact(id: "c1")))
        transport.open()
        transport.deliver(["type": "state", "state": "active"])
        XCTAssertEqual(audio.routes.last, .speaker)
    }
}

/// Микрофон, о котором ещё не спрашивали; запоминает, был ли запрос.
private final class UnaskedMicrophone: MicrophonePermissionProviding {
    var asked = false
    var isGranted: Bool { false }
    func request() async -> Bool { asked = true; return true }
}
