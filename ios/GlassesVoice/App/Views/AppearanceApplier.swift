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
    static func apply(_ appearance: AppAppearance) {
        // Окна сцен приложения (клавиатура и окно звонка — выше обычного уровня).
        let windows = UIApplication.shared.connectedScenes.compactMap { $0 as? UIWindowScene }.flatMap(\.windows)
        for window in windows where window.windowLevel == .normal {
            window.overrideUserInterfaceStyle = appearance.interfaceStyle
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
