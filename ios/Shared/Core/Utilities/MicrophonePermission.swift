//
//  MicrophonePermission.swift
//  Inly · Ядро: утилиты
//
//  Что делает: системное разрешение на микрофон (`AVAudioApplication`): состояние и запрос с ожиданием ответа.
//  Зачем: один код вместо трёх копий в моделях ассистента, переводчика и часов (рефакторинг 24.09).
//  Связи: MicrophonePermissionProviding, AppContainer (iPhone), GlassesVoiceWatchApp (часы).
//

import AVFoundation

/// Системное разрешение на микрофон.
@MainActor
struct MicrophonePermission: MicrophonePermissionProviding {
    /// Разрешение уже дано.
    var isGranted: Bool { AVAudioApplication.shared.recordPermission == .granted }

    /// Спрашивает разрешение (системный запрос — только если ещё не спрашивали).
    func request() async -> Bool {
        switch AVAudioApplication.shared.recordPermission {
        case .granted:
            return true
        case .denied:
            return false
        default:
            return await withCheckedContinuation { continuation in
                AVAudioApplication.requestRecordPermission { allowed in
                    continuation.resume(returning: allowed)
                }
            }
        }
    }
}
