//
//  TabBarIndex.swift
//  Inly · Контракты (приложение и UI-тесты)
//
//  Что делает: номера кнопок нижней панели вкладок в порядке `AppTab.allCases`.
//  Зачем: на iPhone XCUITest не видит идентификаторы кнопок панели вкладок и берёт их по номеру; номера — здесь, а не
//  числами в тестах: «Общение» стоит первой (2.0), «Настройки» — последней; вкладок две (ADR-025), и сдвиг порядка
//  снова поменяет номера. Совпадение с `AppTab` проверяет AppTabOrderTests.
//  Связи: AppTab (порядок), GlassesVoiceUITests, AppTabOrderTests.
//

import Foundation

/// Номера вкладок на нижней панели.
enum TabBarIndex {
    /// «Общение».
    static let communication = 0
    /// «Настройки» (15.10).
    static let settings = 1
}
