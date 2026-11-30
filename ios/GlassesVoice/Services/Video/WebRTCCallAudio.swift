//
//  WebRTCCallAudio.swift
//  Inly · Сервисы / Видео
//
//  Что делает: звук звонка контакту через WebRTC — микрофон и динамик ведёт аудиоустройство libwebrtc, здесь только
//  аудиосессия (категория, активация CallKit) и маршрут («Телефон», «Динамик», гарнитура).
//  Зачем: ADR-015, C-0012 — голос в одном peer connection с видео (Opus), без PCM-реле; движок звонка работает с ним
//  как с любым `CallAudio`, PCM не идёт вовсе (C-0029: PCM-реле и конвейер удалены, H-0031).
//  Связи: CallAudio, CallAudioActivity, CallEngine+Media (звук звонка контакту), VideoPeerFactory.makeForCall (ручной режим).
//

#if VIDEO_CALLS
import AVFoundation
import Foundation
import WebRTC

/// Звук звонка, который ведёт WebRTC.
@MainActor
final class WebRTCCallAudio: CallAudio {
    /// Звук включён.
    private(set) var isRunning = false
    /// Прерывания приходят через CallKit (удержание), здесь не сообщаются.
    var onInterrupted: ((String) -> Void)?
    /// Аудиосессией владеет CallKit: `setActive` не вызывается.
    var sessionOwnedBySystem = false

    /// Аудиосессия WebRTC.
    private let rtc = RTCAudioSession.sharedInstance()

    /// Включает звук WebRTC: категория звонка, активация (если не CallKit), маршрут.
    func start(route: CallAudioRoute) throws {
        guard !isRunning else { return }
        rtc.useManualAudio = true
        rtc.lockForConfiguration()
        defer { rtc.unlockForConfiguration() }
        try rtc.setCategory(.playAndRecord, mode: .voiceChat, options: [.allowBluetoothHFP, .allowBluetoothA2DP])
        if !sessionOwnedBySystem { try rtc.setActive(true) }
        rtc.audioSessionDidActivate(AVAudioSession.sharedInstance())
        rtc.isAudioEnabled = true
        isRunning = true
        CallAudioActivity.isRunning = true
        apply(route)
        AppLog.shared.note(.audio, "звонок: звук WebRTC включён")
    }

    /// Пользователь выбрал звук.
    func selectCallRoute(_ route: CallAudioRoute) {
        guard isRunning else { return }
        rtc.lockForConfiguration()
        defer { rtc.unlockForConfiguration() }
        apply(route)
    }

    /// Выключает звук WebRTC.
    func stop() {
        guard isRunning else { return }
        isRunning = false
        CallAudioActivity.isRunning = false
        rtc.isAudioEnabled = false
        rtc.audioSessionDidDeactivate(AVAudioSession.sharedInstance())
        if !sessionOwnedBySystem {
            rtc.lockForConfiguration()
            try? rtc.setActive(false)
            rtc.unlockForConfiguration()
        }
        AppLog.shared.note(.audio, "звонок: звук WebRTC выключен")
    }

    /// Маршрут: «Динамик» — громкая связь, «Телефон» — у уха, гарнитура — её вход (сессия уже заблокирована).
    private func apply(_ route: CallAudioRoute) {
        do {
            switch route {
            case .speaker:
                try rtc.overrideOutputAudioPort(.speaker)
            case .receiver:
                try rtc.overrideOutputAudioPort(.none)
                if let builtIn = rtc.session.availableInputs?.first(where: { $0.portType == .builtInMic }) {
                    try rtc.setPreferredInput(builtIn)
                }
            case .port(let uid):
                try rtc.overrideOutputAudioPort(.none)
                if let port = rtc.session.availableInputs?.first(where: { $0.uid == uid }) {
                    try rtc.setPreferredInput(port)
                }
            }
            AppLog.shared.note(.audio, "звонок: маршрут \(CallAudioRoute.describe(route))")
        } catch {
            AppLog.shared.note(.audio, "звонок: маршрут не принят — \(error.localizedDescription)")
        }
    }
}
#endif
