//
//  AppLockTests.swift
//  Inly · Тесты: блокировка кодом
//
//  Что делает: проверяет блокировку: холодный старт заблокирован, верный код снимает, неверные — пауза 30 с и
//  удвоение до 5 мин, автоблокировка по времени в фоне, выключение стирает код, флаг в UserDefaults сильнее Keychain.
//  Зачем: ошибка здесь — либо переписка открыта, либо владелец заперт (ADR-066); правила общие с Android.
//  Связи: AppLock, InMemorySecureStore.
//

import XCTest
@testable import GlassesVoice

/// Тесты блокировки кодом.
@MainActor
final class AppLockTests: XCTestCase {
    /// Время на стене.
    private var wall = Date(timeIntervalSince1970: 1_000_000)
    /// Монотонное время, с.
    private var mono: TimeInterval = 0
    /// Отдельные настройки теста.
    private var defaults: UserDefaults!
    /// Keychain в памяти.
    private var secure: InMemorySecureStore!

    override func setUp() {
        super.setUp()
        defaults = UserDefaults(suiteName: "AppLockTests")
        defaults.removePersistentDomain(forName: "AppLockTests")
        secure = InMemorySecureStore()
    }

    /// Блокировка над общими хранилищами (новый «запуск»).
    private func makeLock() -> AppLock {
        AppLock(defaults: defaults, secureStore: secure, now: { [unowned self] in wall }, uptime: { [unowned self] in mono })
    }

    func testSetPinThenColdStartIsLocked() async {
        // Первый запуск.
        let first = makeLock()
        XCTAssertFalse(first.isLocked)
        await first.setPin("1234")
        XCTAssertTrue(first.isEnabled)
        XCTAssertFalse(first.isLocked)
        XCTAssertFalse((secure.string(for: "lock.hash") ?? "").contains("1234"))
        // Холодный старт.
        let second = makeLock()
        XCTAssertTrue(second.isLocked)
        let result = await second.check("1234")
        XCTAssertEqual(result, .ok)
        XCTAssertFalse(second.isLocked)
    }

    func testWrongPinsPauseAndDouble() async {
        await makeLock().setPin("1234")
        // Холодный старт.
        let lock = makeLock()
        for left in stride(from: 4, through: 1, by: -1) {
            let result = await lock.check("0000")
            XCTAssertEqual(result, .wrong(attemptsLeft: left))
        }
        var result = await lock.check("0000")
        XCTAssertEqual(result, .paused(until: wall.addingTimeInterval(30)))
        result = await lock.check("1234")
        XCTAssertEqual(result, .paused(until: wall.addingTimeInterval(30)), "на паузе верный код не принимается")
        wall = wall.addingTimeInterval(30)
        result = await lock.check("0000")
        XCTAssertEqual(result, .paused(until: wall.addingTimeInterval(60)))
        defaults.set(12, forKey: "lock.failures")
        wall = wall.addingTimeInterval(60)
        result = await lock.check("0000")
        XCTAssertEqual(result, .paused(until: wall.addingTimeInterval(300)), "не дольше 5 минут")
        wall = wall.addingTimeInterval(300)
        result = await lock.check("1234")
        XCTAssertEqual(result, .ok)
        XCTAssertEqual(defaults.integer(forKey: "lock.failures"), 0)
    }

    func testAutoLockAfterTimeout() async {
        // Приложение.
        let lock = makeLock()
        await lock.setPin("1234")
        lock.movedToBackground()
        mono += 59
        lock.movedToForeground()
        XCTAssertFalse(lock.isLocked)
        lock.movedToBackground()
        mono += 60
        lock.movedToForeground()
        XCTAssertTrue(lock.isLocked)
        lock.unlockWithBiometric()
        lock.setTimeout(.immediate)
        lock.movedToBackground()
        lock.movedToForeground()
        XCTAssertTrue(lock.isLocked)
    }

    func testDisableAndReinstall() async {
        // Приложение.
        let lock = makeLock()
        await lock.setPin("1234")
        lock.setBiometric(true)
        lock.disable()
        XCTAssertFalse(lock.isEnabled)
        XCTAssertFalse(lock.isBiometricEnabled)
        XCTAssertEqual(secure.string(for: "lock.hash") ?? "", "")
        lock.setBiometric(true)
        XCTAssertFalse(lock.isBiometricEnabled, "биометрия без кода не включается")
        // Переустановка: Keychain остался, UserDefaults стёрт.
        await lock.setPin("1234")
        defaults.removePersistentDomain(forName: "AppLockTests")
        XCTAssertFalse(makeLock().isLocked)
    }
}
