//
//  CallVideoControlling.swift
//  Inly · Сервисы / Видео
//
//  Что делает: видео идущего звонка для движка и экрана — камера (вкл/выкл, фронтальная/основная), видео собеседника,
//  транспорт, «экраны» своей камеры и собеседника; сигналы, фон приложения, конец звонка.
//  Зачем: план 2026-10-17-video-calls (Ф3): CallEngine и экран звонка не зависят от WebRTC — в сборке без видео
//  (`VIDEO_CALLS_ENABLED=NO`) реализации нет, а тесты подставляют фейк.
//  Связи: VideoCallSession (реализация под `#if VIDEO_CALLS`), CallEngine+Video, CallViewModel; FakeCallVideo (тесты).
//

import Foundation

/// Видео идущего звонка.
@MainActor
protocol CallVideoControlling: AnyObject {
    /// Моя камера включена.
    var isCameraOn: Bool { get }
    /// Камера собеседника включена (по его сигналу `video`).
    var isPeerCameraOn: Bool { get }
    /// Кадры собеседника идут (можно показывать его видео).
    var hasPeerVideo: Bool { get }
    /// Своя камера — фронтальная.
    var usesFrontCamera: Bool { get }
    /// Камера запрещена в Настройках.
    var isCameraDenied: Bool { get }
    /// Чем идёт видео.
    var transport: VideoTransport { get }
    /// «Экран» видео собеседника.
    var remoteTarget: any VideoRenderTarget { get }
    /// «Экран» своей камеры (превью).
    var localTarget: any VideoRenderTarget { get }

    /// Включить / выключить свою камеру (разрешение спрашивается при первом включении).
    func setCamera(on: Bool)
    /// Переключить фронтальную / основную камеру.
    func switchCamera()
    /// Сигнал видео (`video`, `sdp_offer`, `sdp_answer`, `ice`, `keyframe`); остальные пропускаются.
    func handle(_ signal: CallSignal)
    /// Связь с сервером восстановилась после обрыва (видео WebRTC могло порваться — звонящий пробует заново).
    func relayRestored()
    /// Разговор начался: звонящий предлагает peer connection — голос идёт в нём (ADR-015).
    func startVoice()
    /// Микрофон в peer connection: выкл. — тишина собеседнику.
    func setMicrophone(_ on: Bool)
    /// Конец звонка: камера, peer connection и кодеки закрыты.
    func close()
}
