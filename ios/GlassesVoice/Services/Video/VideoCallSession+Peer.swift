//
//  VideoCallSession+Peer.swift
//  Inly · Сервисы / Видео
//
//  Что делает: переговоры WebRTC видеозвонка — peer connection с ICE-серверами звонка и одним видеотрансивером
//  `sendrecv`, предложение (только звонящий) и ответ, кандидаты ICE (trickle, ранние — в очередь), сторож ICE:
//  не соединилось за `ice_timeout_s` — один перезапуск ICE, второй провал — звонок завершается (ADR-015); путь видео
//  (p2p / TURN) — серверу в статистику.
//  Зачем: план 2026-10-17-video-calls (Ф3), §4.10: голос и видео только в WebRTC (C-0029).
//  Связи: VideoCallSession, VideoPeerEvents, VideoIceConfig, VideoPath, CallCommand (webRtcFailed).
//

#if VIDEO_CALLS
import Foundation
import WebRTC

/// Переговоры WebRTC видеозвонка.
extension VideoCallSession {
    /// Видеотрансивер peer connection.
    var videoTransceiver: RTCRtpTransceiver? {
        peer?.transceivers.first { $0.mediaType == .video }
    }

    /// Разговор начался: звонящий сразу предлагает peer connection — голос идёт в нём (ADR-015, C-0012).
    func startVoice() {
        guard context.isCaller, !closed else { return }
        Task { await offer() }
    }

    /// Микрофон: выкл. микрофон или удержание — собеседнику тишина без пересогласования.
    func setMicrophone(_ on: Bool) {
        microphoneOn = on
        audioTrack?.isEnabled = on
    }

    /// Предложение SDP (звонящий): первое или с перезапуском ICE.
    func offer(restart: Bool = false) async {
        guard context.isCaller, !negotiating, !closed else { return }
        negotiating = true
        defer { negotiating = false }
        guard let peer = await makePeer() else { return webRtcFailed() }
        do {
            // Ограничения: перезапуск ICE — новые креды и кандидаты.
            let constraints = RTCMediaConstraints(mandatoryConstraints: restart ? [kRTCMediaConstraintsIceRestart: kRTCMediaConstraintsValueTrue] : nil,
                                                  optionalConstraints: nil)
            let offer = try await Self.describe(peer, offer: true, constraints: constraints)
            try await Self.apply(offer, remote: false, to: peer)
            guard self.peer === peer else { return }
            context.send(.sdpOffer(offer.sdp))
            log.note(.talk, "видео: предложение отправлено\(restart ? " (перезапуск ICE)" : "")")
            // Первое предложение: не соединилось за таймаут — звонок завершается (ADR-015); перезапуск — второй провал тоже.
            watchIce { [weak self] in self?.webRtcFailed() }
        } catch {
            log.note(.error, "видео: предложение не создано — \(error.localizedDescription)")
            webRtcFailed()
        }
    }

    /// Ответ на предложение (собеседник; повторное предложение — перезапуск ICE).
    func answer(_ sdp: String) async {
        guard !context.isCaller, !closed, let peer = await makePeer() else { return }
        do {
            try await Self.apply(RTCSessionDescription(type: .offer, sdp: sdp), remote: true, to: peer)
            hasRemoteDescription = true
            flushCandidates()
            // Трансивер из предложения — в обе стороны: моя камера может включиться позже.
            videoTransceiver?.setDirection(.sendRecv, error: nil)
            // Звук из предложения — в обе стороны с моим микрофоном.
            if let audioTransceiver = peer.transceivers.first(where: { $0.mediaType == .audio }) {
                audioTransceiver.setDirection(.sendRecv, error: nil)
                audioTransceiver.sender.track = audioTrack
            }
            routeLocalVideo()
            let answer = try await Self.describe(peer, offer: false, constraints: RTCMediaConstraints(mandatoryConstraints: nil, optionalConstraints: nil))
            try await Self.apply(answer, remote: false, to: peer)
            guard self.peer === peer else { return }
            context.send(.sdpAnswer(answer.sdp))
            log.note(.talk, "видео: ответ отправлен")
        } catch {
            log.note(.error, "видео: ответ не создан — \(error.localizedDescription)")
        }
    }

    /// Ответ собеседника на моё предложение (звонящий).
    func acceptAnswer(_ sdp: String) async {
        guard context.isCaller, let peer else { return }
        do {
            try await Self.apply(RTCSessionDescription(type: .answer, sdp: sdp), remote: true, to: peer)
            hasRemoteDescription = true
            flushCandidates()
        } catch {
            log.note(.error, "видео: ответ собеседника не принят — \(error.localizedDescription)")
        }
    }

    /// Кандидат ICE собеседника: до его SDP — в очередь; пустой (конец кандидатов) — пропуск.
    func addCandidate(_ sdp: String, mid: String?, index: Int) {
        guard !sdp.isEmpty else { return }
        // Кандидат WebRTC.
        let candidate = RTCIceCandidate(sdp: sdp, sdpMLineIndex: Int32(index), sdpMid: mid)
        guard hasRemoteDescription, let peer else { return pendingCandidates.append(candidate) }
        peer.add(candidate) { _ in }
    }

    /// Ранние кандидаты — в peer connection.
    func flushCandidates() {
        guard let peer else { return }
        pendingCandidates.forEach { peer.add($0) { _ in } }
        pendingCandidates = []
    }

    /// Событие peer connection.
    func handlePeer(_ event: VideoPeerEvents.Event) {
        guard !closed else { return }
        switch event {
        case .candidate(let candidate):
            context.send(.ice(candidate: candidate.sdp, mid: candidate.sdpMid, index: Int(candidate.sdpMLineIndex)))
        case .track(let track):
            remoteTrack?.remove(remote)
            remoteTrack = track
            track.add(remote)
        case .ice(let state):
            iceChanged(state)
        }
    }

    /// Состояние ICE: соединилось — путь в статистику; провал и долгий обрыв — решает звонящий.
    func iceChanged(_ state: RTCIceConnectionState) {
        switch state {
        case .connected, .completed:
            guard !iceConnected else { return }
            iceConnected = true
            iceWatch?.cancel()
            log.note(.talk, "видео: ICE соединён")
            reportPath()
        case .failed:
            iceConnected = false
            log.note(.talk, "видео: ICE не соединился")
            if context.isCaller { iceFailed() }
        case .disconnected:
            iceConnected = false
            // Обрыв: ждём восстановления не дольше таймаута, затем — как провал.
            if context.isCaller { watchIce { [weak self] in self?.iceFailed() } }
        default:
            break
        }
    }

    /// Провал ICE (звонящий): один перезапуск, второй провал — голоса и видео нет, звонок завершается (ADR-015).
    func iceFailed() {
        guard !closed else { return }
        if restarts < VideoTuning.iceRestarts {
            restarts += 1
            Task { await offer(restart: true) }
        } else {
            webRtcFailed()
        }
    }

    /// Сторож ICE: не соединилось за таймаут сервера — `action`.
    func watchIce(_ action: @escaping @MainActor () -> Void) {
        iceWatch?.cancel()
        // Таймаут ICE (с).
        let timeout = ice?.iceTimeout ?? VideoTuning.iceTimeout
        iceWatch = Task { [weak self] in
            try? await Task.sleep(nanoseconds: UInt64(timeout * 1_000_000_000))
            guard let self, !Task.isCancelled, !self.iceConnected, !self.closed else { return }
            self.log.note(.talk, "видео: ICE не соединился за \(Int(timeout)) с")
            action()
        }
    }

    /// Peer connection звонка (создаётся один раз): ICE-серверы с сервера, видеотрансивер звонящего, свой трек.
    func makePeer() async -> RTCPeerConnection? {
        if let peer { return peer }
        // ICE-серверы (ошибка сервера — только публичный STUN: P2P и реле всё равно есть).
        let ice = await loadIce()
        guard self.peer == nil, !closed else { return self.peer }
        // Настройки peer connection.
        let config = RTCConfiguration()
        config.iceServers = Self.rtcServers(ice.servers, only443: false)
        config.sdpSemantics = .unifiedPlan
        config.bundlePolicy = .maxBundle
        config.rtcpMuxPolicy = .require
        // Смена сети (Wi‑Fi ↔ LTE) — новые кандидаты без нового звонка.
        config.continualGatheringPolicy = .gatherContinually
        // Отладка сети «только 443» (C-0012): аргумент запуска -iceRelayOnly — только TURN по TLS на :443, без p2p.
        if ProcessInfo.processInfo.arguments.contains("-iceRelayOnly") {
            config.iceTransportPolicy = .relay
            config.iceServers = Self.rtcServers(ice.servers, only443: true)
        }
        guard let peer = factory.peerConnection(with: config, constraints: RTCMediaConstraints(mandatoryConstraints: nil, optionalConstraints: nil),
                                                delegate: events) else {
            log.note(.error, "видео: peer connection не создан")
            return nil
        }
        self.peer = peer
        // Свой источник и трек (держать сильной ссылкой — ERR-0255).
        let source = factory.videoSource()
        localSource = source
        localTrack = factory.videoTrack(with: source, trackId: "inly-video")
        // Голос: трек микрофона (Opus), m-line звука первой.
        let audio = factory.audioTrack(with: factory.audioSource(with: nil), trackId: "inly-audio")
        audio.isEnabled = microphoneOn
        audioTrack = audio
        if context.isCaller {
            peer.add(audio, streamIds: ["inly"])
            // Видео в обе стороны: моя камера может быть выключена, а собеседника — нет.
            let both = RTCRtpTransceiverInit()
            both.direction = .sendRecv
            both.streamIds = ["inly"]
            peer.addTransceiver(of: .video, init: both)
        }
        routeLocalVideo()
        return peer
    }

    /// ICE-серверы звонка (один раз на звонок).
    func loadIce() async -> VideoIceConfig {
        if let ice { return ice }
        do {
            let loaded = try await context.iceServers()
            ice = loaded
            log.note(.talk, "видео: ICE-серверов \(loaded.servers.count), таймаут \(Int(loaded.iceTimeout)) с")
            return loaded
        } catch {
            log.note(.error, "видео: ICE-серверы не получены — только STUN (\(error.localizedDescription))")
            let fallback = VideoIceConfig(servers: [.init(urls: VideoTuning.fallbackStun, username: nil, credential: nil)])
            ice = fallback
            return fallback
        }
    }

    /// Закрывает peer connection (переход на реле, конец звонка).
    func closePeer() {
        iceWatch?.cancel()
        remoteTrack?.remove(remote)
        remoteTrack = nil
        peer?.close()
        peer = nil
        localTrack = nil
        localSource = nil
        audioTrack = nil
        hasRemoteDescription = false
        pendingCandidates = []
        iceConnected = false
    }

    /// Путь видео по выбранной паре кандидатов — серверу (через секунду: пара к этому времени известна).
    func reportPath() {
        Task { [weak self] in
            try? await Task.sleep(nanoseconds: UInt64(VideoTuning.pathProbeDelay * 1_000_000_000))
            guard let self, let peer = self.peer, !self.closed else { return }
            // Отчёт WebRTC.
            let report: RTCStatisticsReport = await withCheckedContinuation { done in peer.statistics { done.resume(returning: $0) } }
            let path = Self.path(from: report)
            self.context.send(.videoPath(path.rawValue))
            self.log.note(.talk, "видео: путь \(path.rawValue)")
        }
    }

    /// ICE-серверы для WebRTC. `turns:` — без проверки сертификата: встроенный в libwebrtc iOS список корней
    /// не доверяет Let's Encrypt (ни ECDSA, ни RSA), TLS-соединение рвётся и relay через 443 не рождается (C-0012).
    /// Безопасно: звук шифрует DTLS-SRTP с отпечатками из нашего сигналинга (wss), TLS у TURN только маскирует трафик.
    nonisolated static func rtcServers(_ servers: [VideoIceConfig.Server], only443: Bool) -> [RTCIceServer] {
        servers.compactMap { server in
            let urls = only443 ? server.urls.filter { $0.hasPrefix("turns:") && $0.contains(":443") } : server.urls
            guard !urls.isEmpty else { return nil }
            let tls = urls.contains { $0.hasPrefix("turns:") }
            return RTCIceServer(urlStrings: urls, username: server.username, credential: server.credential,
                                tlsCertPolicy: tls ? .insecureNoCheck : .secure)
        }
    }

    /// Путь из отчёта: выбранная пара транспорта (или выдвинутая успешная), типы кандидатов и адрес TURN.
    nonisolated static func path(from report: RTCStatisticsReport) -> VideoPath {
        // Записи отчёта по id.
        let stats = report.statistics
        let pairID = stats.values.first { $0.type == "transport" }?.values["selectedCandidatePairId"] as? String
        let pair = pairID.flatMap { stats[$0] } ?? stats.values.first {
            $0.type == "candidate-pair" && ($0.values["nominated"] as? Bool ?? false) && ($0.values["state"] as? String) == "succeeded"
        }
        let local = (pair?.values["localCandidateId"] as? String).flatMap { stats[$0] }
        let remote = (pair?.values["remoteCandidateId"] as? String).flatMap { stats[$0] }
        return VideoPath.classify(localType: local?.values["candidateType"] as? String, localURL: local?.values["url"] as? String,
                                  remoteType: remote?.values["candidateType"] as? String)
    }

    /// Своё описание (предложение или ответ).
    nonisolated static func describe(_ peer: RTCPeerConnection, offer: Bool, constraints: RTCMediaConstraints) async throws -> RTCSessionDescription {
        try await withCheckedThrowingContinuation { done in
            // Ответ WebRTC: описание или ошибка.
            let handler: (RTCSessionDescription?, Error?) -> Void = { sdp, error in
                if let sdp { done.resume(returning: sdp) } else { done.resume(throwing: error ?? CallFailure.server(code: "sdp", status: 0)) }
            }
            if offer { peer.offer(for: constraints, completionHandler: handler) } else { peer.answer(for: constraints, completionHandler: handler) }
        }
    }

    /// Ставит описание своим или собеседника.
    nonisolated static func apply(_ sdp: RTCSessionDescription, remote: Bool, to peer: RTCPeerConnection) async throws {
        try await withCheckedThrowingContinuation { (done: CheckedContinuation<Void, Error>) in
            // Ответ WebRTC: ошибка или успех.
            let handler: (Error?) -> Void = { error in
                if let error { done.resume(throwing: error) } else { done.resume() }
            }
            if remote { peer.setRemoteDescription(sdp, completionHandler: handler) } else { peer.setLocalDescription(sdp, completionHandler: handler) }
        }
    }
}
#endif
