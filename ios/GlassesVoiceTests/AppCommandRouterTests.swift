//
//  AppCommandRouterTests.swift
//  Inly · Юнит-тесты: маршрутизатор команд
//
//  Что делает: проверяет кнопки машины и гарнитуры («Сейчас играет»): «пауза/стоп» завершают идущий звонок «Общения»,
//  «играть» звонок не трогает, «вперёд/назад» и «играть/пауза» завершают; в покое ни одна кнопка ничего не делает.
//  Зачем: Inly без ИИ (ADR-025) — старта ассистента и перевода в маршрутизаторе нет, остались звонки «Общения»;
//  кнопки машины не начинают звонок сами и не запускают сессию.
//  Связи: AppCommandRouter (NowPlayingHandling), RecordingCall (SessionControlling).
//

import XCTest
@testable import GlassesVoice

/// Звонок «Общения» для маршрутизатора: считает пуск и остановку; `isActive` и `handledBySystem` задаёт тест.
@MainActor
final class RecordingCall: SessionControlling {
    /// Идёт ли звонок.
    var isActive: Bool
    /// Кнопки обрабатывает система (CallKit): «стоп» маршрутизатора звонок не трогает.
    var handledBySystem = false
    /// Сколько раз начинали.
    private(set) var starts = 0
    /// Сколько раз завершали.
    private(set) var stops = 0

    /// Звонок в состоянии `active`.
    init(active: Bool) { isActive = active }

    /// Пуск (кнопки машины звонок не начинают — счётчик для проверки).
    func start() async { starts += 1 }

    /// Остановка.
    func stop() {
        stops += 1
        isActive = false
    }
}

/// Кнопки «Сейчас играет» в маршрутизаторе команд.
@MainActor
final class AppCommandRouterTests: XCTestCase {
    /// «Пауза» и «стоп» (мост направляет обе в `nowPlayingStop`) во время звонка кладут трубку.
    func testStopDuringCallEndsIt() {
        // Идёт звонок.
        let call = RecordingCall(active: true)
        // Маршрутизатор над звонком.
        let router = AppCommandRouter(call: call)
        router.nowPlayingStop()
        XCTAssertEqual(call.stops, 1)
        XCTAssertFalse(call.isActive)
    }

    /// В покое ни одна кнопка ничего не запускает.
    func testButtonsWhileIdleStartNothing() {
        // Звонка нет.
        let call = RecordingCall(active: false)
        // Маршрутизатор над звонком.
        let router = AppCommandRouter(call: call)
        router.nowPlayingStop()
        router.nowPlayingPlay()
        router.nowPlayingSkip()
        router.nowPlayingToggle()
        XCTAssertEqual(call.starts, 0, "the buttons never start a call")
        XCTAssertEqual(call.stops, 0)
    }

    /// Руль «вперёд/назад» и «играть/пауза» во время звонка — «Закончить»; «играть» звонок не трогает.
    func testSkipAndToggleEndTheCallAndPlayDoesNot() {
        // Идёт звонок.
        let call = RecordingCall(active: true)
        // Маршрутизатор над звонком.
        let router = AppCommandRouter(call: call)
        router.nowPlayingPlay()
        XCTAssertEqual(call.stops, 0, "play keeps the call")
        router.nowPlayingSkip()
        XCTAssertEqual(call.stops, 1, "skip ends the call")
        call.isActive = true
        router.nowPlayingToggle()
        XCTAssertEqual(call.stops, 2, "play/pause ends the call")
    }
}
