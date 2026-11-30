//
//  CallEngineVideoTests.swift
//  Inly · Тесты звонков
//
//  Что делает: связка движка звонка с видео на фейках — видео появляется с началом разговора (сервер разрешил), звонок
//  «Видео» включает камеру сразу, сигналы и `hello.video` доходят до видео, восстановление сокета — тоже, ICE-серверы —
//  с сервера по id звонка, камера переводит звук «у уха» на «Динамик»; конец звонка закрывает видео; без флага сервера
//  голос всё равно идёт в WebRTC.
//  Зачем: план 2026-10-17-video-calls (Ф3): видео — дополнение к звонку, звук и деньги не меняются.
//  Связи: CallEngine+Video, FakeCallVideo, FakeCallBackend, FakeCallTransport, FakeCallAudio.
//

import XCTest
@testable import GlassesVoice

/// Тесты видео в движке звонка.
@MainActor
final class CallEngineVideoTests: XCTestCase {
    /// Сервер звонков.
    private var backend: FakeCallBackend!
    /// Звук.
    private var audio: FakeCallAudio!
    /// Сокет реле.
    private var transport: FakeCallTransport!
    /// Созданные видео.
    private var videos: [FakeCallVideo] = []

    /// Свежие фейки.
    override func setUp() async throws {
        backend = FakeCallBackend()
        audio = FakeCallAudio()
        transport = FakeCallTransport()
        videos = []
    }

    /// Движок с видео; `enabled` — флаг сервера.
    private func makeEngine(enabled: Bool = true) -> CallEngine {
        let engine = CallEngine(backend: backend, audio: audio, microphone: PreviewMicrophonePermission(granted: true),
                                makeSignal: { [unowned self] in CallSignalClient(transport: self.transport, delays: [0], grace: 30) })
        engine.videoEnabled = { enabled }
        engine.makeVideo = { [unowned self] context in
            let video = FakeCallVideo(context: context)
            self.videos.append(video)
            return video
        }
        return engine
    }

    /// Даёт отработать задачам главного актора.
    private func settle() async {
        for _ in 0..<30 { await Task.yield() }
    }

    /// Исходящий «Видео»: видео создаётся с ответом, камера включается сразу; звонящий — роль предложения SDP.
    func testVideoCallStartsCameraWhenAnswered() async {
        let engine = makeEngine()
        var request = CallRequest(target: .contact(id: "c1"))
        request.video = true
        await engine.call(request)
        XCTAssertEqual(backend.requests.first?.body["kind"] as? String, "video")
        transport.open()
        XCTAssertTrue(videos.isEmpty, "no video before the answer")
        transport.deliver(["type": "state", "state": "active", "answered_at": 1_790_000_000])
        XCTAssertEqual(videos.count, 1)
        XCTAssertEqual(videos[0].cameraRequests, [true])
        XCTAssertTrue(videos[0].context.isCaller)
        XCTAssertEqual(videos[0].context.callID, backend.ticket.callID)
        XCTAssertTrue(engine.canUseVideo)
    }

    /// Обычный звонок: видео доступно, камера выключена; сигналы и `hello.video` — видео.
    func testSignalsAndCommandsGoThroughVideo() async throws {
        let engine = makeEngine()
        await engine.answer(callID: backend.ticket.callID, role: .callee)
        transport.open()
        transport.deliver(["type": "state", "state": "active", "answered_at": 1_790_000_000])
        let video = try XCTUnwrap(videos.first)
        XCTAssertEqual(video.cameraRequests, [], "the camera is off by default")
        XCTAssertFalse(video.context.isCaller)
        transport.deliver(["type": "sdp_offer", "sdp": "v=0"])
        transport.deliver(["type": "video", "on": true, "transport": "webrtc"])
        transport.deliver(["type": "hello", "leg": "callee", "state": "active", "video": ["transport": "relay", "peer_on": true]])
        XCTAssertEqual(video.signals, [.sdpOffer("v=0"), .video(on: true, transport: "webrtc"), .video(on: true, transport: "relay")])
        video.context.send(.sdpAnswer("v=1"))
        XCTAssertTrue(transport.texts.contains(#"{"sdp":"v=1","type":"sdp_answer"}"#))
        let ice = try await video.context.iceServers()
        XCTAssertEqual(ice, backend.ice)
        XCTAssertEqual(backend.iceQueries, [backend.ticket.callID])
    }

    /// Камера включилась — «у уха» → «Динамик»; реле восстановилось — видео знает; конец звонка закрывает видео.
    func testCameraMovesAudioToSpeakerAndHangupClosesVideo() async throws {
        let engine = makeEngine()
        await engine.call(CallRequest(target: .contact(id: "c1")))
        transport.open()
        transport.deliver(["type": "state", "state": "active", "answered_at": 1_790_000_000])
        let video = try XCTUnwrap(videos.first)
        engine.routeChanged(to: .receiver)
        video.context.cameraStarted()
        XCTAssertEqual(engine.currentRoute, .speaker)
        transport.drop(code: 1006)
        await settle()
        transport.open()
        XCTAssertEqual(video.restored, 1)
        engine.hangUp()
        XCTAssertTrue(video.closed)
        XCTAssertNil(engine.video)
    }

    /// Без флага видео сессия всё равно есть — голос идёт в WebRTC (ADR-015).
    func testVoiceSessionWithoutVideoFlag() async {
        let off = makeEngine(enabled: false)
        await off.call(CallRequest(target: .contact(id: "c1")))
        transport.open()
        transport.deliver(["type": "state", "state": "active", "answered_at": 1_790_000_000])
        XCTAssertNotNil(off.video)
        XCTAssertEqual(videos.first?.voiceStarts, 1)
        off.hangUp()
    }

    /// С3 · Камера выкл на сервере: `503 video_off` при создании — звонок идёт как обычный, со звуком (Android, H-0043).
    func test_С3_VideoOffOnCreateFallsBackToAudioCall() async throws {
        backend.createFailure = .server(code: "video_off", status: 503)
        let engine = makeEngine()
        var request = CallRequest(target: .contact(id: "c1"))
        request.video = true
        await engine.call(request)
        XCTAssertGreaterThan(backend.requests.count, 1, "на 503 video_off — повтор без видео")
        XCTAssertEqual(backend.requests.last?.video, false, "повтор — обычный звонок, без видео")
    }
}
