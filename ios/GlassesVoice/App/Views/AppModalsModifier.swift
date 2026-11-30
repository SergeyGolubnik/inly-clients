//
//  AppModalsModifier.swift
//  Inly · Оболочка приложения · Подвью
//
//  Что делает: модальные окна поверх вкладок — полноэкранный онбординг и лист согласия на уведомления (26.09); флаги
//  показа живут в сервисах. Листов «Баланс», «Согласие на облачный ИИ» и окна черновика ассистента нет — Inly без ИИ
//  (ADR-025).
//  Зачем: одно место для модальных окон приложения; корневой экран только подключает модификатор.
//  Связи: AppRootView (`.appModals`), OnboardingService, OnboardingScreen, PushService + PushConsentScreen.
//

import SwiftUI

/// Модальные окна приложения: онбординг и согласие на уведомления.
struct AppModalsModifier: ViewModifier {
    /// Онбординг: флаг полноэкранного показа.
    @Bindable var onboarding: OnboardingService
    /// Пуш-уведомления: флаг листа согласия (nil — без него: превью).
    var push: PushService?

    /// Содержимое с модальными окнами.
    func body(content: Content) -> some View {
        content
            // Иллюстрированная инструкция (владелец, 19.09): один раз при первом запуске, потом — из настроек.
            .fullScreenCover(isPresented: $onboarding.present) {
                OnboardingScreen(onboarding: onboarding)
            }
            // Согласие на уведомления (26.09, ADR-0018): после онбординга и ещё раз через 3 дня после «Не сейчас».
            .sheet(isPresented: pushConsentShown) {
                if let push { PushConsentScreen(push: push) }
            }
    }

    /// Показан ли лист согласия на уведомления.
    private var pushConsentShown: Binding<Bool> {
        Binding(get: { push?.present ?? false }, set: { shown in if !shown { push?.present = false } })
    }
}

/// Подключение модальных окон приложения.
extension View {
    /// Онбординг и согласие на уведомления поверх этой вью.
    func appModals(onboarding: OnboardingService, push: PushService? = nil) -> some View {
        modifier(AppModalsModifier(onboarding: onboarding, push: push))
    }
}

#if DEBUG
#Preview("Модальные окна: уведомления") {
    // Контейнер превью; лист согласия на уведомления открыт.
    let container = AppContainer.preview()
    container.push.present = true
    return InlyColor.screenBackground.ignoresSafeArea()
        .appModals(onboarding: container.onboarding, push: container.push)
        .environment(container)
}

#Preview("Модальные окна: онбординг") {
    // Контейнер превью; онбординг открыт.
    let container = AppContainer.preview()
    container.onboarding.present = true
    return InlyColor.screenBackground.ignoresSafeArea()
        .appModals(onboarding: container.onboarding)
        .environment(container)
}
#endif
