//
//  VideoLoopback.swift
//  Inly · Сервисы / Видео
//
//  Что делает: петля видео внутри приложения — камера (или синтетические кадры) → peer connection «отправитель» →
//  peer connection «получатель», без сервера: SDP с кандидатами (без trickle), только видеотрек, звука нет; итог —
//  кадры, размер, время соединения и первого кадра, снимок аудиосессии до и после.
//  Зачем: спайк Ф12 плана «Общение» (17.10): проверить, что WebRTC 154 работает в нашем приложении, ходит видео и не
//  трогает аудиосессию звонка (`WebRTCCallAudio`); сигналинг через реле и TURN — Ф13.
//  Связи: VideoPeerFactory, VideoFrameCounter, SyntheticFrameCapturer, AudioSessionSnapshot, VideoAudioIsolation,
//  VideoLoopbackResult; VideoProbeViewModel (DEBUG), VideoLoopbackTests.
//

#if VIDEO_CALLS
import AVFoundation
import Foundation
import WebRTC

/// Петля видео WebRTC внутри приложения.
final class VideoLoopback: NSObject, RTCPeerConnectionDelegate {
    /// Откуда кадры.
    enum Source {
        /// Фронтальная камера iPhone.
        case camera
        /// Синтетические кадры (симулятор, тесты).
        case synthetic
    }

    /// Ошибка петли.
    enum Failure: LocalizedError {
        /// Фабрика не создала peer connection.
        case peerConnection
        /// Нет камеры или подходящего формата.
        case camera
        /// SDP не получен.
        case sdp(String)

        /// Текст для журнала и отладочного экрана.
        var errorDescription: String? {
            switch self {
            case .peerConnection: return "peer connection was not created"
            case .camera: return "no camera or format"
            case .sdp(let step): return "sdp: \(step)"
            }
        }
    }

    /// Сколько ждать сбора кандидатов ICE (секунды).
    static let gatheringTimeout: TimeInterval = 3
    /// Фабрика без звука.
    private let factory: RTCPeerConnectionFactory
    /// Счётчик кадров получателя.
    private let counter = VideoFrameCounter()
    /// Замок состояния ICE (колбэки — на потоке сигналинга WebRTC).
    private let lock = NSLock()
    /// Отправитель.
    private var sender: RTCPeerConnection?
    /// Получатель.
    private var receiver: RTCPeerConnection?
    /// Камера (`.camera`).
    private var camera: RTCCameraVideoCapturer?
    /// Синтетический источник (`.synthetic`).
    private var synthetic: SyntheticFrameCapturer?
    /// Когда получатель соединился по ICE.
    private var connectedAt: Date?
    /// Состояние камеры после старта (для итога; пусто — без камеры).
    private var cameraNote = ""
    /// Источник видео отправителя (держится, пока идёт петля: делегат камеры — слабая ссылка).
    private var localSource: RTCVideoSource?
    /// Принятый видеотрек (держится, пока идёт петля).
    private var remoteTrack: RTCVideoTrack?

    /// Петля на фабрике `factory` (по умолчанию — без звука).
    init(factory: RTCPeerConnectionFactory = VideoPeerFactory.make()) {
        self.factory = factory
    }

    /// Гоняет видео `seconds` секунд из `source` и возвращает итог; всё закрывает сама.
    func run(source: Source, seconds: TimeInterval) async -> VideoLoopbackResult {
        // Аудиосессия до петли.
        let before = AudioSessionSnapshot.current()
        // Начало петли.
        let start = Date()
        // Отказ (nil — прошло).
        var failure: String?
        do {
            try await connect(source: source)
            try? await Task.sleep(nanoseconds: UInt64(seconds * 1_000_000_000))
        } catch {
            failure = error.localizedDescription
        }
        // Аудиосессия после петли (до закрытия — пока видео ещё идёт).
        let after = AudioSessionSnapshot.current()
        // Состояние ICE и кадры.
        let connected = lock.withLock { connectedAt }
        let size = counter.size
        var result = VideoLoopbackResult(
            framesReceived: counter.frames, width: Int(size.width), height: Int(size.height),
            connectSeconds: connected.map { $0.timeIntervalSince(start) },
            firstFrameSeconds: counter.firstFrameAt.map { $0.timeIntervalSince(start) },
            audioUnchanged: before == after, audioIsolated: VideoAudioIsolation.isIsolated, failure: failure)
        result.stats = await Self.summary(sender) + " → " + (await Self.summary(receiver))
            + (cameraNote.isEmpty ? "" : " · \(cameraNote) running-now=\(camera?.captureSession.isRunning == true)")
        await close()
        await AppLog.shared.note(failure == nil ? .talk : .error,
                           "видео-петля: кадров \(result.framesReceived), \(result.width)×\(result.height), аудиосессия \(result.audioUnchanged ? "не менялась" : "менялась (своим конвейером или WebRTC)"), звук WebRTC \(result.audioIsolated ? "изолирован" : "НЕ ИЗОЛИРОВАН")") // журнал
        return result
    }

    /// Создаёт пару, запускает источник и обменивает SDP (кандидаты — внутри SDP).
    private func connect(source: Source) async throws {
        // Настройки без серверов ICE: в петле хватает своих адресов.
        let config = RTCConfiguration()
        config.sdpSemantics = .unifiedPlan
        // Пустые ограничения.
        let constraints = RTCMediaConstraints(mandatoryConstraints: nil, optionalConstraints: nil)
        guard let sender = factory.peerConnection(with: config, constraints: constraints, delegate: self),
              let receiver = factory.peerConnection(with: config, constraints: constraints, delegate: self) else {
            throw Failure.peerConnection
        }
        self.sender = sender
        self.receiver = receiver
        // Источник и видеотрек — единственный трек отправителя.
        let videoSource = factory.videoSource()
        // Источник держать: камера WebRTC ссылается на него слабо (17.10 — камера шла, кадров 0; ERR-0255).
        localSource = videoSource
        let track = factory.videoTrack(with: videoSource, trackId: "sova-video")
        // Только отправка.
        let sendOnly = RTCRtpTransceiverInit()
        sendOnly.direction = .sendOnly
        sendOnly.streamIds = ["sova"]
        sender.addTransceiver(with: track, init: sendOnly)
        try await startSource(source, into: videoSource)
        // Предложение с кандидатами.
        let offer = try await describe(sender, offer: true, constraints: constraints)
        try await apply(offer, remote: true, to: receiver)
        // Ответ с кандидатами.
        let answer = try await describe(receiver, offer: false, constraints: constraints)
        try await apply(answer, remote: true, to: sender)
    }

    /// Запускает камеру (без своей аудиосессии) или синтетические кадры.
    private func startSource(_ source: Source, into videoSource: RTCVideoSource) async throws {
        switch source {
        case .synthetic:
            // Синтетические кадры 640×360, 15 к/с.
            let synthetic = SyntheticFrameCapturer(source: videoSource)
            synthetic.start()
            self.synthetic = synthetic
        case .camera:
            // Захват камеры.
            let capturer = RTCCameraVideoCapturer(delegate: videoSource)
            // Только видео: общая аудиосессия остаётся нетронутой.
            capturer.captureSession.automaticallyConfiguresApplicationAudioSession = false
            guard let device = RTCCameraVideoCapturer.captureDevices().first(where: { $0.position == .front })
                    ?? RTCCameraVideoCapturer.captureDevices().first,
                  let format = Self.format(for: device) else { throw Failure.camera }
            // Частота: не выше 30 и не выше формата.
            let fps = min(30, Int(format.videoSupportedFrameRateRanges.map(\.maxFrameRate).max() ?? 30))
            // Ошибка старта камеры (nil — запущена).
            let startError: Error? = await withCheckedContinuation { done in
                capturer.startCapture(with: device, format: format, fps: fps) { done.resume(returning: $0) }
            }
            camera = capturer
            // Состояние камеры для итога: разрешение, сессия, формат.
            let size = CMVideoFormatDescriptionGetDimensions(format.formatDescription)
            cameraNote = "camera auth=\(AVCaptureDevice.authorizationStatus(for: .video).rawValue) running=\(capturer.captureSession.isRunning)"
                + " interrupted=\(capturer.captureSession.isInterrupted) \(size.width)x\(size.height)@\(fps)"
                + (startError.map { " error=\($0.localizedDescription)" } ?? "")
        }
    }

    /// Формат камеры ближе всего к 640×480.
    private static func format(for device: AVCaptureDevice) -> AVCaptureDevice.Format? {
        RTCCameraVideoCapturer.supportedFormats(for: device).min { lhs, rhs in
            // Размеры форматов.
            let a = CMVideoFormatDescriptionGetDimensions(lhs.formatDescription)
            let b = CMVideoFormatDescriptionGetDimensions(rhs.formatDescription)
            return abs(Int(a.width) - 640) + abs(Int(a.height) - 480) < abs(Int(b.width) - 640) + abs(Int(b.height) - 480)
        }
    }

    /// Готовит своё описание (предложение или ответ), ставит его и ждёт сбора кандидатов; возвращает описание с ними.
    private func describe(_ connection: RTCPeerConnection, offer: Bool, constraints: RTCMediaConstraints) async throws -> RTCSessionDescription {
        // Описание без кандидатов.
        let sdp: RTCSessionDescription = try await withCheckedThrowingContinuation { done in
            // Ответ WebRTC: описание или ошибка.
            let handler: (RTCSessionDescription?, Error?) -> Void = { sdp, error in
                if let sdp { done.resume(returning: sdp) } else { done.resume(throwing: error ?? Failure.sdp(offer ? "offer" : "answer")) }
            }
            if offer { connection.offer(for: constraints, completionHandler: handler) } else { connection.answer(for: constraints, completionHandler: handler) }
        }
        try await apply(sdp, remote: false, to: connection)
        // Ждём кандидатов (без trickle: петля обменивается одним SDP в каждую сторону).
        let deadline = Date().addingTimeInterval(Self.gatheringTimeout)
        while connection.iceGatheringState != .complete, Date() < deadline {
            try? await Task.sleep(nanoseconds: 50_000_000)
        }
        return connection.localDescription ?? sdp
    }

    /// Ставит описание `sdp` своим или удалённым у `connection`.
    private func apply(_ sdp: RTCSessionDescription, remote: Bool, to connection: RTCPeerConnection) async throws {
        try await withCheckedThrowingContinuation { (done: CheckedContinuation<Void, Error>) in
            // Ответ WebRTC: ошибка или успех.
            let handler: (Error?) -> Void = { error in
                if let error { done.resume(throwing: error) } else { done.resume() }
            }
            if remote { connection.setRemoteDescription(sdp, completionHandler: handler) } else { connection.setLocalDescription(sdp, completionHandler: handler) }
        }
    }

    /// Статистика `connection` строкой: кодек и счётчики кадров RTP (исходящих — у отправителя, входящих — у получателя).
    private static func summary(_ connection: RTCPeerConnection?) async -> String {
        guard let connection else { return "-" }
        // Отчёт WebRTC.
        let report: RTCStatisticsReport = await withCheckedContinuation { done in connection.statistics { done.resume(returning: $0) } }
        // Все записи отчёта.
        let entries = Array(report.statistics.values)
        // Кодеки по id.
        let codecs = Dictionary(entries.filter { $0.type == "codec" }.map { ($0.id, ($0.values["mimeType"] as? String) ?? "?") }) { first, _ in first }
        return entries.filter { $0.type == "outbound-rtp" || $0.type == "inbound-rtp" }.map { rtp in
            // Поля записи RTP.
            let values = rtp.values
            // Кодек записи.
            let codec = (values["codecId"] as? String).flatMap { codecs[$0] } ?? "?"
            let keys = ["framesEncoded", "framesSent", "framesReceived", "framesDecoded", "framesDropped", "qualityLimitationReason"]
            return "\(rtp.type) \(codec) " + keys.compactMap { key in values[key].map { "\(key)=\($0)" } }.joined(separator: " ")
        }.joined(separator: "; ")
    }

    /// Останавливает источник и закрывает пару.
    private func close() async {
        synthetic?.stop()
        synthetic = nil
        if let camera {
            await withCheckedContinuation { (done: CheckedContinuation<Void, Never>) in camera.stopCapture { done.resume() } }
        }
        camera = nil
        localSource = nil
        lock.withLock { remoteTrack?.remove(counter); remoteTrack = nil }
        sender?.close()
        receiver?.close()
        sender = nil
        receiver = nil
    }

    // MARK: - RTCPeerConnectionDelegate (поток сигналинга WebRTC)

    /// Сигналинг сменился — не нужен.
    func peerConnection(_ peerConnection: RTCPeerConnection, didChange stateChanged: RTCSignalingState) {}
    /// Поток добавлен (Plan B) — не используется.
    func peerConnection(_ peerConnection: RTCPeerConnection, didAdd stream: RTCMediaStream) {}
    /// Поток удалён (Plan B) — не используется.
    func peerConnection(_ peerConnection: RTCPeerConnection, didRemove stream: RTCMediaStream) {}
    /// Нужны переговоры — петля договаривается сама один раз.
    func peerConnectionShouldNegotiate(_ peerConnection: RTCPeerConnection) {}

    /// Состояние ICE: получатель соединился — запомнить время.
    func peerConnection(_ peerConnection: RTCPeerConnection, didChange newState: RTCIceConnectionState) {
        guard peerConnection === receiver, newState == .connected || newState == .completed else { return }
        lock.withLock { if connectedAt == nil { connectedAt = Date() } }
    }

    /// Сбор кандидатов — ждём через `iceGatheringState`.
    func peerConnection(_ peerConnection: RTCPeerConnection, didChange newState: RTCIceGatheringState) {}
    /// Кандидат — уже внутри SDP (без trickle).
    func peerConnection(_ peerConnection: RTCPeerConnection, didGenerate candidate: RTCIceCandidate) {}
    /// Кандидаты удалены — не нужно.
    func peerConnection(_ peerConnection: RTCPeerConnection, didRemove candidates: [RTCIceCandidate]) {}
    /// Получатель принял трек — счётчик кадров на него (единственный видеотрек петли).
    func peerConnection(_ peerConnection: RTCPeerConnection, didAdd rtpReceiver: RTCRtpReceiver, streams mediaStreams: [RTCMediaStream]) {
        guard peerConnection === receiver, let track = rtpReceiver.track as? RTCVideoTrack else { return }
        track.add(counter)
        // Обёртку трека держать: освобождённая обёртка снимает свои «экраны» (17.10 — 31 кадр декодирован, счётчик 0).
        lock.withLock { remoteTrack = track }
    }

    /// Канал данных — не используется.
    func peerConnection(_ peerConnection: RTCPeerConnection, didOpen dataChannel: RTCDataChannel) {}
}
#endif
