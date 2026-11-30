//
//  FakeCallAudio.swift
//  Inly · Тесты звонков
//
//  Что делает: звук звонка без аудиосессии: запоминает запуск, остановку, маршрут запуска и выбор звука.
//  Зачем: CallEngine проверяется без микрофона и динамика (план «Общение», §11).
//  Связи: CallAudio; тесты CallEngineTests, CallEngineSystemTests.
//

import Foundation
@testable import GlassesVoice

/// Звук звонка для тестов.
@MainActor
final class FakeCallAudio: CallAudio {
    /// Запущен.
    private(set) var isRunning = false
    /// Прерывания.
    var onInterrupted: ((String) -> Void)?
    /// Запусков.
    private(set) var starts = 0
    /// Сессией владеет система (CallKit).
    var sessionOwnedBySystem = false
    /// С каким маршрутом запускали.
    private(set) var routes: [CallAudioRoute] = []
    /// Выбранные пользователем маршруты.
    private(set) var selectedRoutes: [CallAudioRoute] = []
    /// Владела ли система сессией при последнем запуске.
    private(set) var startedOwnedBySystem: Bool?

    /// Запуск.
    func start(route: CallAudioRoute) throws {
        isRunning = true
        starts += 1
        routes.append(route)
        startedOwnedBySystem = sessionOwnedBySystem
    }
    /// Выбор звука.
    func selectCallRoute(_ route: CallAudioRoute) { selectedRoutes.append(route) }
    /// Остановка.
    func stop() { isRunning = false }
}
