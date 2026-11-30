//
//  AppTab.swift
//  Inly · Оболочка приложения
//
//  Что делает: перечень вкладок корневого экрана в порядке показа и их значение для `StorageKeys.Defaults.lastTab`.
//  Зачем: вкладки перебираются одним `ForEach` вместо копий; порядок cases — порядок вкладок: UI-тесты берут кнопку
//  панели вкладок по номеру `AppTab.allCases.firstIndex(of:)` (на iPhone идентификатор вкладки XCUITest не видит).
//  Inly без ИИ (ADR-025): вкладок две — «Общение» и «Настройки»; «Помощник», «Перевод» и «Баланс» убраны.
//  Связи: MainTabView (перебор), AppTab+Display (подпись, символ, идентификатор), AppNavigation (восстановление),
//  GlassesVoiceUITests, AppTabOrderTests.
//

import Foundation

/// Вкладка корневого экрана.
enum AppTab: String, CaseIterable, Identifiable, Hashable {
    /// «Общение» — чаты и звонки (первая вкладка).
    case communication
    /// «Настройки» — последней: UI-тесты берут вкладки по номеру.
    case settings

    /// Идентичность для `ForEach` — сама вкладка.
    var id: Self { self }

    /// Значение для `StorageKeys.Defaults.lastTab` (имя case; не менять — сохранено на устройствах).
    var storageValue: String { rawValue }
}
