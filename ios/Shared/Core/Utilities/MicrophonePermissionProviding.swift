//
//  MicrophonePermissionProviding.swift
//  Inly · Ядро: утилиты
//
//  Что делает: протокол доступа к разрешению на микрофон — текущее состояние и запрос.
//  Зачем: движки получают разрешение через init; в превью и тестах — фейк, который не показывает системный запрос.
//  Связи: MicrophonePermission (система), AssistantEngine, TranslationEngine, WatchAssistantEngine, превью.
//

import Foundation

/// Разрешение на микрофон.
@MainActor
protocol MicrophonePermissionProviding {
    /// Разрешение уже дано.
    var isGranted: Bool { get }
    /// Спрашивает разрешение, если ещё не спрашивали; `true`, если микрофон доступен.
    func request() async -> Bool
}
