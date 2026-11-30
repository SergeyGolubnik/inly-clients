//
//  AppTabOrderTests.swift
//  Inly · Тесты оболочки
//
//  Что делает: порядок вкладок («Общение» первой, «Настройки» последней), значения вкладок для хранения, вкладка при
//  запуске (запомненная или «Общение»), отметка «был в «Общении»», ссылка снаружи.
//  Зачем: Inly без ИИ (ADR-025) — вкладок две; прежние имена вкладок (`conversation`, `translate`, `balance`) в
//  настройках устройств ведут в «Общение»; UI-тесты берут вкладки по номеру — порядок зафиксирован здесь.
//  Связи: AppTab, AppNavigation, StorageKeys.Defaults.lastTab / communicationVisited.
//

import XCTest
@testable import GlassesVoice

/// Тесты вкладок и переходов.
@MainActor
final class AppTabOrderTests: XCTestCase {
    /// Свой набор настроек.
    private var defaults: UserDefaults!
    /// Имя набора.
    private let suite = "AppTabOrderTests"

    /// Чистый набор перед каждым тестом.
    override func setUp() async throws {
        defaults = UserDefaults(suiteName: suite)
        defaults.removePersistentDomain(forName: suite)
    }

    /// «Общение» — первая, «Настройки» — последняя; значения хранения — имена case (на устройствах, не менять).
    func testOrderAndStorageValues() {
        XCTAssertEqual(AppTab.allCases, [.communication, .settings])
        XCTAssertEqual(AppTab.allCases.map(\.storageValue), ["communication", "settings"])
    }

    /// Номера кнопок панели для UI-тестов совпадают с порядком вкладок: «Общение» — 0, «Настройки» — 1.
    func testTabBarIndexMatchesOrder() {
        XCTAssertEqual(AppTab.allCases.firstIndex(of: .communication), 0)
        XCTAssertEqual(AppTab.allCases.firstIndex(of: .settings), 1)
    }

    /// Вкладка при запуске: запомненная, а без неё и с прежними именами вкладок — «Общение».
    func testInitialTab() {
        XCTAssertEqual(AppNavigation.initialTab(stored: nil, isExistingInstall: false), .communication)
        XCTAssertEqual(AppNavigation.initialTab(stored: nil, isExistingInstall: true), .communication)
        XCTAssertEqual(AppNavigation.initialTab(stored: "translate", isExistingInstall: false), .communication)
        XCTAssertEqual(AppNavigation.initialTab(stored: "conversation", isExistingInstall: true), .communication)
        XCTAssertEqual(AppNavigation.initialTab(stored: "settings", isExistingInstall: true), .settings)
        XCTAssertEqual(AppNavigation.initialTab(stored: "unknown", isExistingInstall: true), .communication)
    }

    /// Первая вкладка запоминается сразу: следующий запуск — снова она.
    func testFirstTabIsRememberedAtOnce() {
        _ = AppNavigation(defaults: defaults, isExistingInstall: false)
        XCTAssertEqual(AppNavigation(defaults: defaults, isExistingInstall: true).tab, .communication)
    }

    /// Отметка «был в «Общении»» ставится при выборе «Общения» и остаётся между запусками.
    func testVisitedCommunication() {
        defaults.set(AppTab.settings.storageValue, forKey: StorageKeys.Defaults.lastTab)
        let navigation = AppNavigation(defaults: defaults, isExistingInstall: true)
        XCTAssertEqual(navigation.tab, .settings)
        XCTAssertFalse(navigation.hasVisitedCommunication)
        navigation.tab = .communication
        XCTAssertTrue(navigation.hasVisitedCommunication)
        XCTAssertTrue(AppNavigation(defaults: defaults, isExistingInstall: true).hasVisitedCommunication)
    }

    /// Ссылка снаружи: вкладка «Общение» и код — один раз.
    func testOpenLink() {
        let navigation = AppNavigation()
        navigation.openLink(code: "7K2M9QXA")
        XCTAssertEqual(navigation.tab, .communication)
        XCTAssertEqual(navigation.takePendingLinkCode(), "7K2M9QXA")
        XCTAssertNil(navigation.takePendingLinkCode())
    }

    /// Пуш `communication` ведёт во вкладку «Общение».
    func testPushLink() {
        let navigation = AppNavigation()
        navigation.open(.communication)
        XCTAssertEqual(navigation.tab, .communication)
        XCTAssertEqual(PushLink(url: URL(string: "inly://communication")!), .communication)
    }
}
