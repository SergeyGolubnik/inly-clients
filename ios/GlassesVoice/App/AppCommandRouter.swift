//
//  AppCommandRouter.swift
//  Inly · Оболочка: команды
//
//  Что делает: один путь остановки звонка для кнопок машины и гарнитуры («Сейчас играет»: пауза/стоп/вперёд) и
//  команды «Закончить разговор». Маршрутизатор живёт в контейнере и не зависит от того, какая вкладка на экране.
//  Зачем: раньше эти команды принимал экран «Разговор»; Inly без ИИ (ADR-025) — команд старта ассистента и перевода
//  больше нет, остались звонки «Общения».
//  Связи: AppContainer (создаёт, `listen`), CallEngine (SessionControlling), NowPlayingBridge (NowPlayingHandling),
//  AppNotification, AppLog.
//

import Foundation

/// Маршрутизатор команд звонка.
@MainActor
final class AppCommandRouter: NowPlayingHandling {
    /// Звонок «Общения»: «Стоп» кладёт трубку; под CallKit кнопки гарнитуры обрабатывает система, а не маршрутизатор.
    private let call: (any SessionControlling)?
    /// Подписки на уведомления команд.
    private var observers: [NSObjectProtocol] = []
    /// Журнал приложения.
    private let log = AppLog.shared

    /// Маршрутизатор над звонком.
    init(call: (any SessionControlling)? = nil) {
        self.call = call
    }

    /// Подписывается на команду «Закончить разговор» в `center` (один раз).
    func listen(to center: NotificationCenter = .default) {
        guard observers.isEmpty else { return }
        observers.append(center.addObserver(forName: .sovaStopConversation, object: nil, queue: .main) { [weak self] _ in
            MainActor.assumeIsolated { self?.stopCommand() }
        })
    }

    /// Снимает подписки на команды.
    func stopListening(center: NotificationCenter = .default) {
        observers.forEach(center.removeObserver)
        observers = []
    }

    /// «Закончить разговор»: кладёт трубку; под CallKit завершают системные кнопки (§4.3).
    func stopCommand() {
        if callActive, call?.handledBySystem != true { call?.stop() }
    }

    /// Идёт звонок «Общения».
    private var callActive: Bool { call?.isActive == true }

    /// Кнопка «играть» машины или гарнитуры: звонок уже идёт — ничего не начинаем (начинает пользователь).
    func nowPlayingPlay() {
        guard callActive else { return }
        log.note(.talk, "команда «играть»: идёт звонок")
    }

    /// Кнопки «пауза» и «стоп» машины или гарнитуры — как «Закончи разговор».
    func nowPlayingStop() { stopCommand() }

    /// Кнопки «вперёд/назад» (руль): идёт звонок — закончить; без звонка — ничего.
    func nowPlayingSkip() {
        guard callActive else { return }
        stopCommand()
    }

    /// Кнопка «играть/пауза»: идёт звонок — закончить.
    func nowPlayingToggle() {
        guard callActive else { return }
        stopCommand()
    }
}
