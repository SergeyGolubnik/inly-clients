//
//  CallEngine+Video.swift
//  Inly · Сервисы / Звонки
//
//  Что делает: видео звонка поверх движка — видеосессия создаётся, когда разговор начался (сервер разрешил видео,
//  WebRTC в сборке есть); звонок «Видео» включает камеру сразу; сигналы сигналинга — ей;
//  камера включилась — звук с «у уха» на «Динамик», системе — «видеозвонок»; конец звонка — видео закрыто.
//  Зачем: план 2026-10-17-video-calls (Ф3): видео — дополнение к звонку, звук и перевод не меняются (ADR-0042).
//  Связи: CallEngine, CallVideoControlling, CallVideoContext, CallBackendProviding (`iceServers`), CallSystemUI
//  (`reportVideo`), CallEngine+Signal (сигналы), CallEngine+Media (маршрут); тесты CallEngineVideoTests.
//

import Foundation

/// Видео звонка.
extension CallEngine {
    /// Видео в этом звонке возможно (сессия создана).
    var canUseVideo: Bool { video != nil }

    /// Создаёт видеосессию, если видео доступно; звонок «Видео» — сразу с камерой.
    func startVideoIfAvailable() {
        // Голос идёт в WebRTC: сессия нужна каждому звонку контакту, флаг сервера управляет только камерой.
        guard video == nil, let callID = ticket?.callID, let makeVideo else { return }
        // Связь видеосессии с этим звонком.
        let context = CallVideoContext(
            callID: callID, isCaller: role == .caller,
            send: { [weak self] command in self?.signal?.send(command) },
            iceServers: { [weak self] in
                guard let self else { throw CallFailure.notConfigured }
                return try await self.backend.iceServers(callID: callID)
            },
            cameraStarted: { [weak self] in self?.videoCameraStarted() },
            mediaFailed: { [weak self] in self?.mediaFailed() })
        video = makeVideo(context)
        guard video != nil else { return }
        video?.setMicrophone(!isMuted)
        video?.startVoice()
        log.note(.talk, "звонок: видео доступно\(startsWithVideo ? " — камера сразу" : "")")
        if startsWithVideo { video?.setCamera(on: true) }
    }

    /// Камера включилась: «у уха» с видео неудобно — звук на «Динамик» (как в мессенджерах); системе — видеозвонок.
    func videoCameraStarted() {
        if currentRoute == .receiver || (currentRoute == nil && chosenRoute == nil) { selectRoute(.speaker) }
        if let system, let callUUID { system.reportVideo(id: callUUID, hasVideo: true) }
    }

    /// WebRTC не соединился: голоса нет — звонок кончается (ADR-015).
    func mediaFailed() {
        log.note(.error, "звонок: WebRTC не соединился — завершаю")
        hangUp()
    }

    /// Сигнал видео из реле — видеосессии.
    func handleVideo(_ signal: CallSignal) {
        video?.handle(signal)
    }

    /// Видео после переподключения к реле (`hello.video`): камера собеседника и транспорт.
    func restoreVideo(_ state: CallServerState) {
        guard let restored = state.video, restored.peerOn else { return }
        video?.handle(.video(on: restored.peerOn, transport: restored.transport))
    }

    /// Закрывает видео (конец звонка).
    func stopVideo() {
        video?.close()
        video = nil
    }
}
