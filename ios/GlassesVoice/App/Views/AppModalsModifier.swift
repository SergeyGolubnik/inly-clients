//
//  AppModalsModifier.swift
//  Inly · Оболочка приложения · Подвью
//
//  Что делает: модальные окна поверх вкладок — полноэкранный онбординг и лист согласия на уведомления (26.09); флаги
//  показа живут в сервисах; с последней страницы онбординга открываются восстановление по резервной фразе (C-0050,
//  Ф4b) и перенос с другого телефона по QR (C-0065, Ф4b). Листов «Баланс», «Согласие на облачный ИИ» и окна
//  черновика ассистента нет — Inly без ИИ (ADR-025).
//  Зачем: одно место для модальных окон приложения; корневой экран только подключает модификатор.
//  Связи: AppRootView (`.appModals`), OnboardingService, OnboardingScreen, RecoveryRestoreScreen,
//  TransferReceiveScreen, PushService + PushConsentScreen.
//

import SwiftUI

/// Модальные окна приложения: онбординг и согласие на уведомления.
struct AppModalsModifier: ViewModifier {
    /// Онбординг: флаг полноэкранного показа.
    @Bindable var onboarding: OnboardingService
    /// Пуш-уведомления: флаг листа согласия (nil — без него: превью).
    var push: PushService?
    /// Контейнер зависимостей — сервисы резервной фразы, копии и переноса для первого входа.
    @Environment(AppContainer.self) private var container
    /// Открыт экран восстановления по резервной фразе (поверх онбординга).
    @State private var isRestoring = false
    /// Открыт экран переноса с другого телефона (поверх онбординга).
    @State private var isTransferring = false
    /// Аккаунты, найденные в связке iCloud; непустой список открывает «С возвращением» (C-0125).
    @State private var found: [AutoKey] = []
    /// «Начать заново»: найденный аккаунт больше не предлагается.
    @State private var isReturnDeclined = false
    /// Приложение на экране: ключ возврата проверяется при каждом возвращении.
    @Environment(\.scenePhase) private var scenePhase

    /// Содержимое с модальными окнами.
    func body(content: Content) -> some View {
        content
            // Иллюстрированная инструкция (владелец, 19.09): один раз при первом запуске, потом — из настроек.
            .fullScreenCover(isPresented: $onboarding.present) {
                OnboardingScreen(onboarding: onboarding, onRestore: { isRestoring = true },
                                 onTransfer: { isTransferring = true })
                    // Восстановление по фразе — поверх онбординга (C-0050, Ф4b); итог возврата переписки — из копии.
                    .fullScreenCover(isPresented: $isRestoring) {
                        RecoveryRestoreScreen(viewModel: RecoveryRestoreViewModel(provider: container.recovery),
                                              backup: container.chatBackup, onFinish: finishAfterRestore)
                    }
                    // Аккаунт нашёлся сам — предлагается раньше страниц знакомства (C-0125, ADR-114).
                    .fullScreenCover(isPresented: isReturning) {
                        RecoveryRestoreScreen(viewModel: RecoveryRestoreViewModel(provider: container.recovery, auto: container.autoRestore),
                                              backup: container.chatBackup, found: found,
                                              onSkip: { isReturnDeclined = true }, onFinish: finishAfterReturn)
                    }
                    .task { await lookForAccount() }
                    // Перенос с другого телефона — тоже поверх онбординга (C-0065, Ф4b).
                    .fullScreenCover(isPresented: $isTransferring) {
                        TransferReceiveScreen(viewModel: TransferReceiveViewModel(provider: container.transfer),
                                              onContinue: finishAfterTransfer)
                    }
            }
            // Согласие на уведомления (26.09, ADR-0018): после онбординга и ещё раз через 3 дня после «Не сейчас».
            .sheet(isPresented: pushConsentShown) {
                if let push { PushConsentScreen(push: push) }
            }
            // Ключ возврата — только когда знакомство позади: до этого аккаунт может быть пустым.
            .task(id: scenePhase == .active && !onboarding.present) {
                guard scenePhase == .active, onboarding.isSeen else { return }
                await container.autoRestore.ensure()
            }
    }

    /// Открыт ли экран «С возвращением».
    private var isReturning: Binding<Bool> {
        Binding(get: { !found.isEmpty && !isReturnDeclined && !isRestoring && !isTransferring },
                set: { shown in if !shown { isReturnDeclined = true } })
    }

    /// Ищет ключ: на новом iPhone связка iCloud приезжает не сразу, поэтому несколько попыток.
    private func lookForAccount() async {
        for _ in 0..<Self.lookups where found.isEmpty {
            found = container.autoRestore.found()
            guard found.isEmpty else { return }
            try? await Task.sleep(for: .seconds(2))
            if Task.isCancelled { return }
        }
    }

    /// Сколько раз искать ключ с шагом 2 с.
    private static let lookups = 30

    /// Аккаунт вернулся: закрыть экран и онбординг.
    private func finishAfterReturn() {
        isReturnDeclined = true
        onboarding.finish()
    }

    /// Восстановление закончено: закрыть экран и онбординг так же, как кнопка «Готово».
    private func finishAfterRestore() {
        isRestoring = false
        onboarding.finish()
    }

    /// Перенос закончен: закрыть экран и онбординг так же, как кнопка «Готово».
    private func finishAfterTransfer() {
        isTransferring = false
        onboarding.finish()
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
