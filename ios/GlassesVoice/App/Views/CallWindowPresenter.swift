//
//  CallWindowPresenter.swift
//  Inly · Оболочка приложения
//
//  Что делает: показывает экран звонка в отдельном окне над окном приложения (уровень `.normal + 1`, сдвиг снизу)
//  и убирает его.
//  Зачем: ERR-0206 (12.10, прогон на двух iPhone) — экран звонка слоем `overlay` над вкладками оказывался под открытым
//  листом (карточка контакта, Настройки, «Баланс»): звонок шёл, а «Завершить» не было видно и нажатия уходили в лист.
//  Лист показывается внутри окна приложения и окно звонка не закрывает.
//  Связи: MainTabView (показ по `CallViewModel.isPresented`), CallScreen.
//  Осторожно: окно берёт сцену приложения на переднем плане (иначе — первую); тёмная тема — как у вкладок.
//

import SwiftUI
import UIKit

/// Окно экрана звонка поверх листов приложения.
@MainActor
final class CallWindowPresenter {
    /// Окно звонка, пока экран звонка показан.
    private var window: UIWindow?

    /// Показывает `content` в окне над приложением; при уже открытом окне ничего не делает.
    func show(_ content: some View) {
        guard window == nil, let scene = Self.activeScene else { return }
        // Клавиатура чата закрывается: окно звонка не ключевое, фокус поля ввода остался бы под ним (ERR-0070).
        scene.windows.forEach { $0.endEditing(true) }
        // Экран звонка в окне без своего фона: фон рисует сам экран.
        let host = UIHostingController(rootView: AnyView(content))
        host.view.backgroundColor = .clear
        let window = UIWindow(windowScene: scene)
        window.windowLevel = .normal + 1
        window.overrideUserInterfaceStyle = .dark
        window.rootViewController = host
        window.isHidden = false
        host.view.transform = CGAffineTransform(translationX: 0, y: window.bounds.height)
        UIView.animate(withDuration: 0.3) { host.view.transform = .identity }
        self.window = window
    }

    /// Убирает окно звонка сдвигом вниз.
    func hide() {
        guard let window else { return }
        self.window = nil
        UIView.animate(withDuration: 0.25) {
            window.rootViewController?.view.transform = CGAffineTransform(translationX: 0, y: window.bounds.height)
        } completion: { _ in
            window.isHidden = true
        }
    }

    /// Сцена приложения на переднем плане, иначе — первая подключённая.
    private static var activeScene: UIWindowScene? {
        // Сцены окон приложения.
        let scenes = UIApplication.shared.connectedScenes.compactMap { $0 as? UIWindowScene }
        return scenes.first { $0.activationState == .foregroundActive } ?? scenes.first
    }
}
