//
//  VideoCallSession.swift
//  Inly · Сервисы / Видео
//
//  Что делает: видео идущего звонка на WebRTC 154 — своя камера (вкл/выкл, смена, пауза в фоне), камера и видео
//  собеседника, «экраны» для экрана звонка; переговоры peer connection — +Peer.
//  Один peer connection на звонок, только видео (звук — наш конвейер, ADR-0042); предложение делает звонящий.
//  Зачем: план 2026-10-17-video-calls (Ф3), §4.10 плана «Общение»: видео везде и всем (владелец 11.10); в фоне
//  и на блокировке камера выключается, звонок продолжается.
//  Связи: CallVideoControlling, CallVideoContext, VideoPeerFactory, VideoCameraFeed, VideoMediaRouter, VideoRendererHub,
//  VideoPeerEvents; CallEngine+Video (создаёт), CallViewModel (читает).
//

#if VIDEO_CALLS
import AVFoundation
import Foundation
import Observation
import UIKit
import WebRTC

/// Видео идущего звонка на WebRTC.
@MainActor
@Observable
final class VideoCallSession: CallVideoControlling {
    /// Моя камера включена.
    private(set) var isCameraOn = false
    /// Камера собеседника включена.
    var isPeerCameraOn = false
    /// Кадры собеседника идут.
    var hasPeerVideo = false
    /// Своя камера — фронтальная.
    private(set) var usesFrontCamera = true
    /// Камера запрещена в Настройках.
    private(set) var isCameraDenied = false
    /// Чем идёт видео: всегда WebRTC (реле видео убрано, C-0029); поле — требование `CallVideoControlling`.
    var transport: VideoTransport = .webrtc

    /// «Экран» видео собеседника.
    var remoteTarget: any VideoRenderTarget { remote }
    /// «Экран» своей камеры.
    var localTarget: any VideoRenderTarget { camera.preview }

    /// Связь со звонком.
    @ObservationIgnored let context: CallVideoContext
    /// Фабрика WebRTC без звука (ADR-0042: только VideoPeerFactory).
    @ObservationIgnored let factory: RTCPeerConnectionFactory
    /// Кадры собеседника (видеотрек) — «экранам».
    @ObservationIgnored let remote = VideoRendererHub()
    /// Камера с превью.
    @ObservationIgnored let camera: VideoCameraFeed
    /// Развоз кадров между потоками.
    @ObservationIgnored let router: VideoMediaRouter
    /// События peer connection на главном потоке.
    @ObservationIgnored let events = VideoPeerEvents()
    /// Peer connection (создаётся, когда видео понадобилось).
    @ObservationIgnored var peer: RTCPeerConnection?
    /// Источник своего видео — сильная ссылка (ERR-0255).
    @ObservationIgnored var localSource: RTCVideoSource?
    /// Свой видеотрек — сильная ссылка (ERR-0255).
    @ObservationIgnored var localTrack: RTCVideoTrack?
    /// Свой звуковой трек: голос звонка в peer connection (ADR-015, сильная ссылка).
    @ObservationIgnored var audioTrack: RTCAudioTrack?
    /// Микрофон идёт собеседнику (выкл. микрофон и удержание — тишина).
    @ObservationIgnored var microphoneOn = true
    /// Видеотрек собеседника — сильная ссылка: освобождённая обёртка снимает «экраны» (ERR-0255).
    @ObservationIgnored var remoteTrack: RTCVideoTrack?
    /// ICE-серверы звонка (запрашиваются один раз).
    @ObservationIgnored var ice: VideoIceConfig?
    /// Кандидаты собеседника, пришедшие раньше его SDP.
    @ObservationIgnored var pendingCandidates: [RTCIceCandidate] = []
    /// SDP собеседника уже установлен.
    @ObservationIgnored var hasRemoteDescription = false
    /// ICE соединён.
    @ObservationIgnored var iceConnected = false
    /// Сторож соединения ICE (звонящий).
    @ObservationIgnored var iceWatch: Task<Void, Never>?
    /// Перезапусков ICE после провала.
    @ObservationIgnored var restarts = 0
    /// Идут переговоры (предложение или ответ).
    @ObservationIgnored var negotiating = false
    /// Камеру выключил уход в фон (вернуть при возвращении).
    @ObservationIgnored var pausedInBackground = false
    /// Включение/выключение камеры.
    @ObservationIgnored var cameraTask: Task<Void, Never>?
    /// Подписки на фон и возвращение.
    @ObservationIgnored var observers: [NSObjectProtocol] = []
    /// Звонок закончился.
    @ObservationIgnored var closed = false
    /// Журнал.
    @ObservationIgnored let log = AppLog.shared

    /// Видео звонка `context` на фабрике `factory`.
    init(context: CallVideoContext, factory: RTCPeerConnectionFactory = VideoPeerFactory.makeForCall()) {
        self.context = context
        self.factory = factory
        camera = VideoCameraFeed(preview: VideoRendererHub())
        router = VideoMediaRouter()
        camera.router = router
        events.onEvent = { [weak self] event in self?.handlePeer(event) }
        remote.onFirstFrame = { [weak self] in
            guard let self else { return }
            self.hasPeerVideo = true
            self.log.note(.talk, "видео: кадры собеседника пошли (\(self.transport.rawValue))")
        }
        observeBackground()
    }

    // MARK: - CallVideoControlling

    /// Включить / выключить свою камеру.
    func setCamera(on: Bool) {
        pausedInBackground = false
        guard on != isCameraOn, !closed else { return }
        cameraTask?.cancel()
        cameraTask = Task { [weak self] in await self?.applyCamera(on) }
    }

    /// Фронтальная ↔ основная.
    func switchCamera() {
        usesFrontCamera.toggle()
        guard isCameraOn else { return }
        cameraTask?.cancel()
        cameraTask = Task { [weak self] in
            guard let self else { return }
            await self.camera.stop()
            _ = await self.camera.start(front: self.usesFrontCamera)
            self.log.note(.talk, "видео: камера \(self.usesFrontCamera ? "фронтальная" : "основная")")
        }
    }

    /// Сигнал видео.
    func handle(_ signal: CallSignal) {
        guard !closed else { return }
        switch signal {
        case .video(let on, let transport):
            peerCamera(on: on, transport: transport)
        case .sdpOffer(let sdp):
            Task { await answer(sdp) }
        case .sdpAnswer(let sdp):
            Task { await acceptAnswer(sdp) }
        case .ice(let candidate, let mid, let index):
            addCandidate(candidate, mid: mid, index: index)
        default:
            break
        }
    }

    /// Связь восстановилась: если видео WebRTC не соединено — звонящий перезапускает ICE (сигналы могли потеряться).
    func relayRestored() {
        guard context.isCaller, peer != nil, !iceConnected, !closed else { return }
        Task { await offer(restart: true) }
    }

    /// ICE не сошёлся: голоса и видео нет — звонок завершается (ADR-015).
    func webRtcFailed() {
        guard !closed else { return }
        log.note(.talk, "звонок: WebRTC не соединился — звука нет")
        context.mediaFailed()
    }

    /// Конец звонка.
    func close() {
        guard !closed else { return }
        closed = true
        cameraTask?.cancel()
        observers.forEach(NotificationCenter.default.removeObserver)
        observers = []
        closePeer()
        router.stop()
        isCameraOn = false
        Task { [camera] in await camera.stop() }
        remote.clear()
        camera.preview.clear()
        log.note(.talk, "видео: закрыто")
    }

    // MARK: - Камера

    /// Включает или выключает камеру и сообщает собеседнику.
    func applyCamera(_ on: Bool) async {
        if on {
            guard await Self.cameraAllowed() else {
                isCameraDenied = true
                log.note(.talk, "видео: камера запрещена в Настройках")
                return
            }
            isCameraDenied = false
            guard await camera.start(front: usesFrontCamera), !Task.isCancelled, !closed else {
                await camera.stop()
                log.note(.error, "видео: камера не запустилась")
                return
            }
            isCameraOn = true
            context.cameraStarted()
            log.note(.talk, "видео: камера включена (\(transport.rawValue))")
            routeLocalVideo()
            announce()
            if context.isCaller, peer == nil { await offer() }
        } else {
            isCameraOn = false
            routeLocalVideo()
            await camera.stop()
            log.note(.talk, "видео: камера выключена")
            announce()
        }
    }

    /// Камера собеседника вкл/выкл (транспорт решает звонящий — теперь всегда WebRTC).
    func peerCamera(on: Bool, transport peerTransport: String) {
        isPeerCameraOn = on
        if !on {
            hasPeerVideo = false
            remote.resetFirstFrame()
        }
        if on, context.isCaller, peer == nil { Task { await offer() } }
    }

    /// Сигнал собеседнику: моя камера; звонящий — ещё и транспорт.
    func announce() {
        context.send(.video(on: isCameraOn, transport: context.isCaller ? transport.rawValue : nil))
    }

    /// Свои кадры — в WebRTC; выключенная камера — никуда (реле видео нет, C-0029).
    func routeLocalVideo() {
        router.route(source: isCameraOn ? localSource : nil)
        videoTransceiver?.sender.track = isCameraOn ? localTrack : nil
    }

    /// Разрешение камеры: не спрашивали — системный запрос.
    static func cameraAllowed() async -> Bool {
        switch AVCaptureDevice.authorizationStatus(for: .video) {
        case .authorized: return true
        case .notDetermined: return await AVCaptureDevice.requestAccess(for: .video)
        default: return false
        }
    }

    /// Фон и блокировка — камера выключается (звонок продолжается), возвращение — включается снова.
    private func observeBackground() {
        // Центр уведомлений.
        let center = NotificationCenter.default
        observers.append(center.addObserver(forName: UIApplication.didEnterBackgroundNotification, object: nil, queue: .main) { [weak self] _ in
            MainActor.assumeIsolated {
                guard let self, self.isCameraOn else { return }
                self.log.note(.talk, "видео: приложение в фоне — камера выключена, звонок идёт")
                self.cameraTask?.cancel()
                self.cameraTask = Task { await self.applyCamera(false) }
                self.pausedInBackground = true
            }
        })
        observers.append(center.addObserver(forName: UIApplication.willEnterForegroundNotification, object: nil, queue: .main) { [weak self] _ in
            MainActor.assumeIsolated {
                guard let self, self.pausedInBackground else { return }
                self.setCamera(on: true)
            }
        })
    }
}
#endif
