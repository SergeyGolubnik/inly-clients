//
//  AppCommandRouterCallTests.swift
//  Inly · Тесты оболочки
//
//  Что делает: звонок «Общения» и команды Siri / гарнитуры / машины (фаза 5): звонок без CallKit «стоп» завершает,
//  под CallKit — нет (кнопки обрабатывает система, иначе двойное завершение); без звонка «стоп» ничего не делает.
//  Зачем: план «Общение» §4.3; в Inly нет ассистента и перевода (ADR-025) — команда ведёт только к звонку.
//  Связи: AppCommandRouter, RecordingCall (SessionControlling).
//

import XCTest
@testable import GlassesVoice

/// Тесты маршрутизатора команд со звонком.
@MainActor
final class AppCommandRouterCallTests: XCTestCase {
    /// «Стоп» Siri и кнопки «Сейчас играет»: звонок без CallKit завершается, под CallKit — нет.
    func testStopLeavesACallKitCallToTheSystem() {
        // Идёт звонок.
        let call = RecordingCall(active: true)
        // Маршрутизатор над звонком.
        let router = AppCommandRouter(call: call)
        call.handledBySystem = true
        router.stopCommand()
        router.nowPlayingToggle()
        XCTAssertEqual(call.stops, 0, "CallKit ends the call itself")
        call.handledBySystem = false
        router.stopCommand()
        XCTAssertEqual(call.stops, 1)
    }

    /// Без звонка «Закончить разговор» ничего не делает.
    func testStopWithoutACallDoesNothing() {
        // Звонка нет.
        let call = RecordingCall(active: false)
        // Маршрутизатор над звонком.
        let router = AppCommandRouter(call: call)
        router.stopCommand()
        XCTAssertEqual(call.stops, 0)
        XCTAssertEqual(call.starts, 0)
    }
}
