//
//  AppLockWindowPresenter.swift
//  Inly · Оболочка приложения
//
//  Что делает: показывает экран блокировки или заставку в отдельном окне над окном приложения (уровень
//  `.normal + 0.5` — под окном звонка) и убирает его.
//  Зачем: C-0047 — слой `overlay` оказался бы под открытыми листами (как у звонка, ERR-0206); звонок блокировкой не
//  закрывается (ADR-066).
//  Связи: AppRootView, AppLockOverlay.
//

import SwiftUI
import UIKit

/// Окно блокировки поверх листов приложения.
@MainActor
final class AppLockWindowPresenter {
    /// Окно, пока показано.
    private var window: UIWindow?

    /// Показывает `content`; уже показано — заменяет содержимое.
    func show(_ content: some View) {
        if let host = window?.rootViewController as? UIHostingController<AnyView> {
            host.rootView = AnyView(content)
            return
        }
        guard let scene = Self.scene else { return }
        scene.windows.forEach { $0.endEditing(true) }
        // Окно без своего фона: фон рисует экран.
        let host = UIHostingController(rootView: AnyView(content))
        host.view.backgroundColor = .clear
        let window = UIWindow(windowScene: scene)
        window.windowLevel = .normal + 0.5
        window.rootViewController = host
        window.isHidden = false
        self.window = window
    }

    /// Убирает окно.
    func hide() {
        window?.isHidden = true
        window = nil
    }

    /// Сцена приложения на переднем плане, иначе — первая подключённая.
    private static var scene: UIWindowScene? {
        // Сцены окон приложения.
        let scenes = UIApplication.shared.connectedScenes.compactMap { $0 as? UIWindowScene }
        return scenes.first { $0.activationState == .foregroundActive } ?? scenes.first
    }
}
