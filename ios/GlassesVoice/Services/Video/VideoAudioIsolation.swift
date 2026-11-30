//
//  VideoAudioIsolation.swift
//  Inly · Сервисы / Видео
//
//  Что делает: выключает собственный звук WebRTC до создания фабрики — ручной режим `RTCAudioSession`
//  (`useManualAudio`) и запрет звука (`isAudioEnabled = false`).
//  Зачем: план «Общение» §4 / Ф12 (11.10): видео — отдельный peer connection без аудиотреков, звук звонка и перевод —
//  только наш конвейер; второй замок к «немому» устройству (`SilentAudioDevice`), если какая-то часть WebRTC всё же
//  обратится к `RTCAudioSession`.
//  Связи: VideoPeerFactory (вызывает первым), SilentAudioDevice, AudioSessionSnapshot.
//

#if VIDEO_CALLS
import Foundation
import WebRTC

/// Изоляция звука WebRTC.
enum VideoAudioIsolation {
    /// Ручной режим и запрет звука `RTCAudioSession` (повторный вызов ничего не меняет).
    static func apply() {
        // Аудиосессия WebRTC (обёртка над общей `AVAudioSession`).
        let session = RTCAudioSession.sharedInstance()
        session.useManualAudio = true
        session.isAudioEnabled = false
    }

    /// WebRTC не активировал аудиосессию и звук у него запрещён.
    static var isIsolated: Bool {
        // Аудиосессия WebRTC.
        let session = RTCAudioSession.sharedInstance()
        return session.useManualAudio && !session.isAudioEnabled && !session.isActive
    }
}
#endif
