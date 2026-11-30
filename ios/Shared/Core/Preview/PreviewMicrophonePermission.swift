//
//  PreviewMicrophonePermission.swift
//  Inly · Ядро: превью и тесты (DEBUG, iPhone и часы)
//
//  Что делает: разрешение на микрофон с заданным ответом, без системного запроса.
//  Зачем: превью и юнит-тесты не трогают микрофон; отказ показывает карточку ошибки вместо старта сессии.
//  Связи: MicrophonePermissionProviding, AppContainer.preview, тесты движков.
//

#if DEBUG
import Foundation

/// Разрешение на микрофон без системы (DEBUG).
@MainActor
struct PreviewMicrophonePermission: MicrophonePermissionProviding {
    /// Ответ на запрос.
    var granted = false
    /// Разрешение уже дано.
    var isGranted: Bool { granted }
    /// Отвечает заданным значением.
    func request() async -> Bool { granted }
}
#endif
