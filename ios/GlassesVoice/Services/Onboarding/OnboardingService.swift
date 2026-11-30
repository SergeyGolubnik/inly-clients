//
//  OnboardingService.swift
//  Inly · Онбординг
//
//  Что делает: решает, показывать ли иллюстрированную инструкцию при запуске, и запоминает, что она показана.
//  Зачем: владелец, 19.09 — один раз при первом запуске, потом — из настроек; скриншоты и UI-тесты её не видят.
//  Связи: AppContainer (создаёт), AppModalsModifier (полноэкранный показ), OnboardingViewModel, RootViewModel (при появлении), SettingsScreen (лист),
//  StorageKeys, LaunchArgument.
//

import Foundation
import Observation

/// Показ онбординга: один раз при первом запуске.
@MainActor
@Observable
final class OnboardingService {
    /// Ключ UserDefaults «онбординг показан» (значение не менять).
    private static let key = StorageKeys.Defaults.onboardingSeen
    /// Показывать ли онбординг сейчас.
    var present = false
    /// Хранилище отметки показа.
    private let defaults: UserDefaults

    /// Сервис с хранилищем отметки (в тестах и превью — отдельный набор).
    init(defaults: UserDefaults = .standard) {
        self.defaults = defaults
        #if DEBUG
        // UI-тест первого запуска: онбординг снова как у новой установки.
        if LaunchArgument.firstLaunch.isPresent { defaults.removeObject(forKey: Self.key) }
        #endif
    }

    /// Первый запуск (не UI-тесты и не скриншоты): открыть инструкцию.
    func presentIfNeeded() {
        guard !Self.skippedByLaunchArguments, !defaults.bool(forKey: Self.key) else { return }
        present = true
    }

    /// Онбординг пройден раньше (а не пропущен аргументом запуска): лист уведомлений можно показать при запуске (26.09).
    var isSeen: Bool { !Self.skippedByLaunchArguments && defaults.bool(forKey: Self.key) }

    /// Установка старше 2.0 или запуск UI-тестов/скриншотов: первая вкладка — прежняя («Помощник»), а не «Общение»
    /// (план «Общение» §5, «Переход для существующих пользователей»).
    var isExistingInstall: Bool { Self.skippedByLaunchArguments || defaults.bool(forKey: Self.key) }

    /// Аргументы запуска скриншотов и UI-тестов, при которых онбординг не показывается.
    private static var skippedByLaunchArguments: Bool {
        #if DEBUG
        return [LaunchArgument.demo, .openPaywall, .skipOnboarding].contains { $0.isPresent }
        #else
        return false
        #endif
    }

    /// Онбординг пройден или пропущен: запомнить и закрыть.
    func finish(skipped: Bool = false) {
        guard !defaults.bool(forKey: Self.key) else { present = false; return }
        defaults.set(true, forKey: Self.key)
        present = false
    }
}
