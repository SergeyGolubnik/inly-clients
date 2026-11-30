//
//  IdleTimerServiceTests.swift
//  Inly · Юнит-тесты: экран не гаснет
//
//  Что делает: проверяет, что флаг «экран не гаснет» держится, пока его просит хотя бы одна сессия.
//  Зачем: ERR-0016 — переводчик в покое сбрасывал флаг во время разговора на соседней вкладке.
//  Связи: IdleTimerService.
//

import XCTest
@testable import GlassesVoice

/// Один владелец флага «экран не гаснет».
@MainActor
final class IdleTimerServiceTests: XCTestCase {
    /// Покой переводчика не гасит экран, пока идёт разговор.
    func testTranslatorIdleDoesNotResetTheAssistantsRequest() {
        // Значения, которые сервис применил.
        var applied: [Bool] = []
        // Сервис без UIApplication.
        let service = IdleTimerService { applied.append($0) }
        service.setActive(true, for: .assistant)
        service.setActive(false, for: .translator)
        XCTAssertTrue(service.isIdleTimerDisabled, "the conversation still keeps the screen on")
        XCTAssertEqual(applied, [true, true])
        service.setActive(false, for: .assistant)
        XCTAssertFalse(service.isIdleTimerDisabled)
        XCTAssertEqual(applied.last, false)
    }

    /// Обе сессии: экран гаснет только после конца обеих.
    func testBothHoldersMustRelease() {
        // Сервис без UIApplication.
        let service = IdleTimerService { _ in }
        service.setActive(true, for: .assistant)
        service.setActive(true, for: .translator)
        service.setActive(false, for: .assistant)
        XCTAssertTrue(service.isIdleTimerDisabled)
        service.setActive(false, for: .translator)
        XCTAssertFalse(service.isIdleTimerDisabled)
    }
}
