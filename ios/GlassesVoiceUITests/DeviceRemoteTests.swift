//
//  DeviceRemoteTests.swift
//  Inly · UI-тесты
//
//  Что делает: «пульт» для приёмки на iPhone — тест не завершается и исполняет команды с Mac (запуск приложения
//  с аргументами, нажатия, ввод, свайпы, снимок экрана, дерево элементов) в любом приложении: Inly, SpringBoard
//  (системный экран звонка, запросы разрешений), Настройки, Safari.
//  Зачем: владелец 12.10 — агент сам проходит проверки «Звонков» на двух iPhone; владельцу остаются только
//  физические действия (наушники, очки, кнопки, часы).
//  Связи: DeviceRemoteServer.swift (канал), DeviceRemoteRunner.swift (команды), Scripts/device-remote.mjs (Mac).
//  Осторожно: включается только явно — `TEST_RUNNER_GV_REMOTE=1` и
//  `-only-testing:GlassesVoiceUITests/DeviceRemoteTests`; в обычном прогоне UI-тестов сразу пропускается.
//

import XCTest

/// Тест-пульт: крутится, пока Mac не пришлёт `stop`.
final class DeviceRemoteTests: XCTestCase {
    /// Цикл пульта: берёт команду, исполняет на главном потоке, возвращает ответ тем же каналом.
    @MainActor
    func testRemote() throws {
        guard ProcessInfo.processInfo.environment["GV_REMOTE"] == "1" else {
            throw XCTSkip("пульт включается только явно (TEST_RUNNER_GV_REMOTE=1)")
        }
        continueAfterFailure = true
        let server = DeviceRemoteServer()
        try server.start()
        var running = true
        while running {
            guard let pending = server.take() else {
                RunLoop.current.run(until: Date().addingTimeInterval(0.05))
                continue
            }
            let (reply, stop) = DeviceRemoteRunner.run(pending.body)
            pending.reply(reply)
            running = !stop
        }
    }
}
