//
//  FakeCallVideo.swift
//  Inly · Тесты звонков
//
//  Что делает: видео звонка без WebRTC — запоминает включения камеры, сигналы, восстановление связи и закрытие;
//  контекст звонка (роль, отправка сигналов) — как его собрал движок.
//  Зачем: план 2026-10-17-video-calls (Ф3): связка CallEngine ↔ видео проверяется без камеры и peer connection.
//  Связи: CallVideoControlling, CallVideoContext; тесты CallEngineVideoTests.
//

import UIKit
@testable import GlassesVoice

/// Видео звонка для тестов.
@MainActor
final class FakeCallVideo: CallVideoControlling {
    /// «Экран» без кадров.
    final class Target: VideoRenderTarget {
        /// Подключить — ничего.
        func attach(_ view: UIView) {}
        /// Отключить — ничего.
        func detach(_ view: UIView) {}
    }

    /// Контекст, с которым движок создал видео.
    let context: CallVideoContext
    /// Моя камера.
    private(set) var isCameraOn = false
    /// Камера собеседника.
    var isPeerCameraOn = false
    /// Кадры собеседника идут.
    var hasPeerVideo = false
    /// Фронтальная камера.
    var usesFrontCamera = true
    /// Камера запрещена.
    var isCameraDenied = false
    /// Транспорт.
    var transport: VideoTransport = .webrtc
    /// «Экран» собеседника.
    let remoteTarget: any VideoRenderTarget = Target()
    /// «Экран» камеры.
    let localTarget: any VideoRenderTarget = Target()
    /// Включения камеры по порядку.
    private(set) var cameraRequests: [Bool] = []
    /// Принятые сигналы.
    private(set) var signals: [CallSignal] = []
    /// Сколько раз связь восстанавливалась.
    private(set) var restored = 0
    /// Закрыто.
    private(set) var closed = false

    /// Видео над контекстом движка.
    init(context: CallVideoContext) {
        self.context = context
    }

    /// Камера вкл/выкл.
    func setCamera(on: Bool) {
        cameraRequests.append(on)
        isCameraOn = on
    }
    /// Смена камеры.
    func switchCamera() { usesFrontCamera.toggle() }
    /// Сигнал.
    func handle(_ signal: CallSignal) { signals.append(signal) }
    /// Связь восстановилась.
    func relayRestored() { restored += 1 }
    /// Сколько раз начат голос.
    var voiceStarts = 0
    /// Микрофон в peer connection.
    var microphoneOn = true
    /// Голос: звонящий предлагает peer connection.
    func startVoice() { voiceStarts += 1 }
    /// Микрофон.
    func setMicrophone(_ on: Bool) { microphoneOn = on }
    /// Конец.
    func close() { closed = true }
}
