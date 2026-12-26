//
//  RootViewModel.swift
//  Inly · Оболочка приложения · ViewModel
//
//  Что делает: реакции корневого экрана — при появлении и смене настроек сервера перечитывает флаги возможностей и
//  журнал (`AppContainer.settingsChanged`), открывает онбординг при первом запуске, включает ленту сообщений и пуши на
//  переднем плане.
//  Зачем: логика, которая раньше жила в AppRootView (ADR-0009: во вью — только композиция). Состояние не копируется:
//  «подписи» для `onChange` вычисляются из сервисов контейнера.
//  Связи: AppRootView (`@State`), AppContainer (settingsChanged, onboarding, push, messages, avatars), тесты
//  RootViewModelTests.
//

import Foundation
import Observation

/// Реакции корневого экрана: настройки, онбординг, лента и пуши.
@MainActor
@Observable
final class RootViewModel {
    /// Настройки подключения к серверу: их смена перечитывает флаги возможностей и журнал.
    struct ConnectionSignature: Equatable {
        /// Токен владельца.
        let appToken: String
        /// Адрес сервера.
        let backendURL: String
    }

    /// Пауза между закрытием онбординга и листом уведомлений (нс): лист не должен встретиться с анимацией закрытия.
    static let pushPromptDelay: UInt64 = 700_000_000

    /// Контейнер зависимостей.
    @ObservationIgnored private let container: AppContainer

    /// Создаёт модель без побочных эффектов; реакции запускает вью (`appear`, `onChange`).
    init(container: AppContainer) {
        self.container = container
    }

    /// Текущие настройки подключения.
    var connectionSignature: ConnectionSignature {
        // Настройки приложения.
        let settings = container.settings
        return ConnectionSignature(appToken: settings.appToken, backendURL: settings.backendURLString)
    }

    /// Тема оформления из настроек (владелец 16.10): смена применяется к окнам сразу.
    var appearance: AppAppearance { container.settings.appearance }

    /// Режим чтения из настроек (C-0126).
    var reading: AppearanceApplier.Reading { .init(container.settings) }

    /// Ставит тему окнам приложения; окно звонка остаётся тёмным (AppearanceApplier).
    func applyAppearance() {
        AppearanceApplier.apply(container.settings.appearance, reading: reading)
    }

    /// Экран появился: флаги возможностей и журнал по настройкам, онбординг при первом запуске.
    func appear() {
        container.settingsChanged()
        container.onboarding.presentIfNeeded()
    }

    /// Сменились настройки подключения к серверу.
    func connectionChanged() {
        container.settingsChanged()
    }

    /// Сменилась фаза сцены: лента сообщений, своё фото и пуши — только на переднем плане.
    func sceneChanged(isActive: Bool) {
        // Тема — и окнам, появившимся после запуска (16.10).
        if isActive { applyAppearance() }
        // Сообщения (2.0-B, Ф9): канал устройства и лента — только на переднем плане живого приложения.
        if container.mode == .live {
            if isActive { container.messages.activate() } else { container.messages.deactivate() }
            // Трансляции геопозиции (C-0118): продолжить после перезапуска можно только с открытого экрана.
            if isActive { container.live.onForeground() }
            // Своё фото после переустановки — с сервера (Ф9c часть 2).
            if isActive { Task { await container.avatars.restoreMyPhoto() } }
            // Каналы (C-0073): ленты и обязанности автора (раздать ключ, новая эпоха) — при каждом открытии.
            if isActive { Task { await container.channels?.start() } }
            // Связанные устройства (C-0040): список и метки привязанным — когда канал успел открыться.
            if isActive {
                Task { @MainActor [container] in
                    try? await Task.sleep(nanoseconds: 3_000_000_000)
                    guard await container.linkedDevices.refresh(), !container.linkedDevices.linked.isEmpty else { return }
                    let store = container.communication.store
                    container.linkedDevices.publishLabels(store.labels.merging(store.phoneNames) { _, phone in phone })
                }
            }
        }
        // Правки в телефонной книге — при каждом открытии (C-0018, ADR-043).
        if isActive { Task { await container.refreshPhoneBook() } }
        // Пуши (26.09): разрешение могли поменять в Настройках iOS; лист — при первом запуске после обновления с 1.0
        // и второй раз через 3 дня после «Не сейчас».
        if isActive {
            Task { @MainActor [weak self] in
                guard let self else { return }
                await self.container.push.refresh()
                self.container.push.offerIfDue(isBlocked: self.container.push.present, onboardingSeen: self.container.onboarding.isSeen)
            }
        }
    }

    /// Онбординг закрыт (пройден или пропущен): лист согласия на уведомления — после анимации закрытия.
    func onboardingClosed() {
        Task { @MainActor [weak self] in
            try? await Task.sleep(nanoseconds: Self.pushPromptDelay)
            // Открыли по ссылке-приглашению: сначала «Добавить в контакты?», согласие — при следующем входе
            // (два листа подряд iOS не показывает, приглашение терялось — ERR-0018).
            guard let self, !self.container.navigation.openedLinkThisLaunch else { return }
            self.container.push.offerAfterOnboarding()
        }
    }
}
