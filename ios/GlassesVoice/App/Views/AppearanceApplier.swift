//
//  AppearanceApplier.swift
//  Inly · Оболочка приложения
//
//  Что делает: ставит выбранную тему (как в системе, светлая, тёмная) окнам приложения через
//  `overrideUserInterfaceStyle`; листы, меню и алерты наследуют её от окна.
//  Зачем: владелец 16.10 — тема телефона и выбор в настройках вместо всегда тёмного приложения. Окно, а не
//  `.preferredColorScheme` на каждом листе: возврат к «как в системе» у SwiftUI не доходит до уже открытых листов.
//  Связи: RootViewModel (applyAppearance), AppAppearance, CallWindowPresenter (окно звонка выше обычного — всегда
//  тёмное, как в WhatsApp; его не трогаем). Сцены CarPlay — не `UIWindowScene`, у машины своя тема.
//

import UIKit

/// Тема окон приложения.
@MainActor
enum AppearanceApplier {
    /// Ставит `appearance` окнам обычного уровня во всех сценах приложения.
    static func apply(_ appearance: AppAppearance, reading: Reading) {
        current = reading
        // Окна сцен приложения (клавиатура и окно звонка — выше обычного уровня).
        let windows = UIApplication.shared.connectedScenes.compactMap { $0 as? UIWindowScene }.flatMap(\.windows)
        for window in windows {
            if window.windowLevel == .normal { window.overrideUserInterfaceStyle = appearance.interfaceStyle }
            // Окно звонка всегда тёмное, но крупный текст и контраст нужны и в нём.
            reading.apply(to: window)
        }
    }

    /// Последний режим чтения: окно звонка появляется позже остальных.
    private static var current: Reading?

    /// Режим чтения — новому окну.
    static func applyReading(to window: UIWindow) {
        current?.apply(to: window)
    }

    /// Режим чтения (C-0126, ADR-116) поверх системных настроек: листы и меню наследуют его от окна.
    struct Reading: Equatable {
        /// Размер текста.
        var textSize = ReadingTextSize.system
        /// «Высокий контраст».
        var highContrast = false
        /// «Жирный текст».
        var boldText = false

        /// Выбор из настроек.
        @MainActor
        init(_ settings: AppSettings) {
            textSize = settings.readingTextSize
            highContrast = settings.readingContrast
            boldText = settings.readingBold
        }

        /// Ставит окну; выключенное возвращает системе.
        @MainActor
        func apply(to window: UIWindow) {
            if textSize == .system {
                window.traitOverrides.remove(UITraitPreferredContentSizeCategory.self)
            } else {
                let system = UIApplication.shared.preferredContentSizeCategory
                window.traitOverrides.preferredContentSizeCategory = Self.category(system, steps: textSize.steps)
            }
            if highContrast {
                window.traitOverrides.accessibilityContrast = .high
            } else {
                window.traitOverrides.remove(UITraitAccessibilityContrast.self)
            }
            if boldText {
                window.traitOverrides.legibilityWeight = .bold
            } else {
                window.traitOverrides.remove(UITraitLegibilityWeight.self)
            }
        }

        /// Размер на `steps` ступеней крупнее системного; своё увеличение — не дальше AX3, системное не режется.
        nonisolated static func category(_ system: UIContentSizeCategory, steps: Int) -> UIContentSizeCategory {
            let all: [UIContentSizeCategory] = [
                .extraSmall, .small, .medium, .large, .extraLarge, .extraExtraLarge, .extraExtraExtraLarge, .accessibilityMedium,
                .accessibilityLarge, .accessibilityExtraLarge, .accessibilityExtraExtraLarge, .accessibilityExtraExtraExtraLarge,
            ]
            let index = all.firstIndex(of: system) ?? 3
            return all[min(index + steps, max(index, 9))]
        }
    }
}

/// Стиль окна UIKit.
extension AppAppearance {
    /// `.unspecified` — как в системе.
    var interfaceStyle: UIUserInterfaceStyle {
        switch self {
        case .system: return .unspecified
        case .light: return .light
        case .dark: return .dark
        }
    }
}
