//
//  VideoSignalingTests.swift
//  Inly · Тесты видео
//
//  Что делает: контракт видео с сервером (backend/API.md) — разбор сигналов `video`/`sdp_offer`/`sdp_answer`/`ice`/
//  `keyframe`, `hello.video` и `kind`, JSON команд видео, ICE-серверы из `ice_servers`, путь видео по кандидатам,
//  `sova.video` во VoIP-пуше и `kind` в теле звонка.
//  Зачем: план 2026-10-17-video-calls (Ф3): сервер и страница браузера понимают те же поля.
//  Связи: CallSignal, CallCommand, CallServerState, VideoIceConfig, VideoPath, CallIncomingPush, CallRequest.
//

import XCTest
@testable import GlassesVoice

/// Тесты сигналов видео.
@MainActor
final class VideoSignalingTests: XCTestCase {
    /// Сигналы видео от сервера; без транспорта — webrtc; SDP без поля — пропуск.
    func testVideoSignalsParse() {
        XCTAssertEqual(CallSignal.parse(["type": "video", "on": true, "transport": "relay"]), .video(on: true, transport: "relay"))
        XCTAssertEqual(CallSignal.parse(["type": "video", "on": false]), .video(on: false, transport: "webrtc"))
        XCTAssertEqual(CallSignal.parse(["type": "sdp_offer", "sdp": "v=0"]), .sdpOffer("v=0"))
        XCTAssertEqual(CallSignal.parse(["type": "sdp_answer", "sdp": "v=1"]), .sdpAnswer("v=1"))
        XCTAssertNil(CallSignal.parse(["type": "sdp_offer"]))
        XCTAssertEqual(CallSignal.parse(["type": "ice", "candidate": "candidate:1", "mid": "0", "index": 0]), .ice(candidate: "candidate:1", mid: "0", index: 0))
        XCTAssertEqual(CallSignal.parse(["type": "keyframe"]), .keyframe)
        XCTAssertTrue(CallSignal.keyframe.isVideo)
        XCTAssertFalse(CallSignal.peerDegraded.isVideo)
        let hello = CallServerState(json: ["state": "active", "kind": "video", "video": ["transport": "relay", "peer_on": true]])
        XCTAssertEqual(hello.video, .init(transport: "relay", peerOn: true))
        XCTAssertTrue(hello.isVideo)
        XCTAssertNil(CallServerState(json: ["state": "active"]).video)
    }

    /// Команды видео — поля, которые ждёт сервер.
    func testVideoCommandsJSON() {
        XCTAssertEqual(CallCommand.video(on: true, transport: "relay").text, #"{"on":true,"transport":"relay","type":"video"}"#)
        XCTAssertEqual(CallCommand.video(on: false, transport: nil).text, #"{"on":false,"type":"video"}"#)
        XCTAssertEqual(CallCommand.sdpOffer("v=0").text, #"{"sdp":"v=0","type":"sdp_offer"}"#)
        XCTAssertEqual(CallCommand.sdpAnswer("v=0").text, #"{"sdp":"v=0","type":"sdp_answer"}"#)
        XCTAssertEqual(CallCommand.ice(candidate: "c", mid: "0", index: 1).text, #"{"candidate":"c","index":1,"mid":"0","type":"ice"}"#)
        XCTAssertEqual(CallCommand.keyframe.text, #"{"type":"keyframe"}"#)
        XCTAssertEqual(CallCommand.videoPath("turn-coturn").text, #"{"path":"turn-coturn","type":"video_path"}"#)
    }

    /// ICE-серверы: адреса строкой или массивом, креды, таймаут сервера; без таймаута — 8 с.
    func testIceConfigParses() {
        let config = VideoIceConfig(json: ["ice_servers": [["urls": ["stun:a:3478"]], ["urls": "turns:b:443?transport=tcp", "username": "u", "credential": "p"], ["urls": []]],
                                           "ice_timeout_s": 6, "relay_fallback": false])
        XCTAssertEqual(config.servers, [.init(urls: ["stun:a:3478"], username: nil, credential: nil), .init(urls: ["turns:b:443?transport=tcp"], username: "u", credential: "p")])
        XCTAssertEqual(config.iceTimeout, 6)
        XCTAssertFalse(config.relayFallback)
        XCTAssertEqual(VideoIceConfig(json: [:]).iceTimeout, VideoTuning.iceTimeout)
    }

    /// Путь видео: свой кандидат TURN — провайдер по адресу; TURN только у собеседника — «turn»; иначе p2p.
    func testVideoPathClassification() {
        XCTAssertEqual(VideoPath.classify(localType: "relay", localURL: "turns:turn.cloudflare.com:443?transport=tcp", remoteType: "srflx"), .turnCloudflare)
        XCTAssertEqual(VideoPath.classify(localType: "relay", localURL: "turn:turn.inly.chat:3478", remoteType: "host"), .turnCoturn)
        XCTAssertEqual(VideoPath.classify(localType: "relay", localURL: nil, remoteType: "host"), .turn)
        XCTAssertEqual(VideoPath.classify(localType: "srflx", localURL: nil, remoteType: "relay"), .turn)
        XCTAssertEqual(VideoPath.classify(localType: "host", localURL: nil, remoteType: "prflx"), .p2p)
        XCTAssertEqual(VideoPath.turnCloudflare.rawValue, "turn-cloudflare")
    }

    /// VoIP-пуш видеозвонка и тело звонка «Видео».
    func testPushAndRequestCarryVideo() {
        let push = CallIncomingPush.parse(["inly": ["kind": "call", "call_id": "AAAAAAAA-BBBB-4CCC-8DDD-EEEEEEEEEEEE", "video": true]])
        XCTAssertEqual(push?.video, true)
        XCTAssertEqual(CallIncomingPush.parse(["inly": ["kind": "call", "call_id": "AAAAAAAA-BBBB-4CCC-8DDD-EEEEEEEEEEEE"]])?.video, false)
        var request = CallRequest(target: .contact(id: "c1"))
        XCTAssertEqual(request.body["kind"] as? String, "audio")
        request.video = true
        XCTAssertEqual(request.body["kind"] as? String, "video")
    }


    /// TURN по TLS — без проверки сертификата (libwebrtc iOS не доверяет Let's Encrypt, C-0012); «только 443» — один turns:443.
    func testRtcServersTlsPolicyAndOnly443() {
        let servers: [VideoIceConfig.Server] = [.init(urls: ["stun:a:3478"], username: nil, credential: nil),
                                                .init(urls: ["turn:a:3478?transport=udp", "turns:a:5349?transport=tcp", "turns:a:443?transport=tcp"], username: "u", credential: "p")]
        let all = VideoCallSession.rtcServers(servers, only443: false)
        XCTAssertEqual(all.map(\.tlsCertPolicy), [.secure, .insecureNoCheck])
        let only = VideoCallSession.rtcServers(servers, only443: true)
        XCTAssertEqual(only.map(\.urlStrings), [["turns:a:443?transport=tcp"]])
        XCTAssertEqual(only.first?.username, "u")
    }
}
