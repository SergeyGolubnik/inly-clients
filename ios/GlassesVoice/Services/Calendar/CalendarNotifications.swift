//
//  CalendarNotifications.swift
//  Inly · Сервисы / Календарь
//
//  Что делает: держит очередь уведомлений iOS в согласии с календарями групп и выбором напоминаний.
//  Зачем: событие могут перенести или удалить на другом телефоне, а поясом и датой управляет система.
//  Связи: AppContainer.launch, ReminderStore, ReminderPlan, CalendarNotices, MessagesStore, GroupsService.
//

import Foundation
import Observation
import UIKit

/// Напоминания этого телефона.
@MainActor
final class CalendarNotifications {
    /// Выбор пользователя.
    let store: ReminderStore
    /// Истории чатов.
    private let messages: MessagesStore
    /// Группы, где человек состоит.
    private let groups: GroupsService?
    /// Очередь системы.
    private let notices: CalendarNotices
    /// Текущее время.
    private let now: () -> Date
    /// Пауза перед пересчётом: подряд приходит много изменений истории.
    private let pause: Duration
    /// Ожидающий пересчёт.
    private var waiting: Task<Void, Never>?
    /// Последний поставленный расчёт; повторно систему не беспокоим.
    private var applied: [ReminderPlan]?

    /// Зависимости; наблюдение начинает `start()`.
    init(store: ReminderStore, messages: MessagesStore, groups: GroupsService?, notices: CalendarNotices = .live,
         now: @escaping () -> Date = Date.init, pause: Duration = .milliseconds(500)) {
        self.store = store
        self.messages = messages
        self.groups = groups
        self.notices = notices
        self.now = now
        self.pause = pause
    }

    /// Следить за историей, группами и выбором, а также за возвращением в приложение и сменой пояса.
    func start() {
        let center = NotificationCenter.default
        for name in [UIApplication.didBecomeActiveNotification, UIApplication.significantTimeChangeNotification,
                     .NSSystemTimeZoneDidChange] {
            center.addObserver(forName: name, object: nil, queue: .main) { [weak self] _ in
                MainActor.assumeIsolated {
                    self?.applied = nil
                    self?.schedule()
                }
            }
        }
        observe()
    }

    /// Уведомления разрешены в системе.
    func isAllowed() async -> Bool { await notices.isAllowed() }

    /// Пересчитать очередь сейчас.
    func refresh() async {
        let active = Set((groups?.groups ?? []).filter { !$0.group.isChannel }.map { GroupChat.key($0.group.id) })
        let plans = ReminderPlan.all(chats: messages.archive.chats, choices: store.choices, active: active,
                                     now: now(), zone: .current)
        guard plans != applied else { return }
        applied = plans
        let requests = plans.map { plan in
            CalendarNotices.request(plan, reminder: store.reminder(chat: plan.chat, event: plan.event.id) ?? .start,
                                    group: GroupChat.groupID(plan.chat).flatMap { groups?.find($0)?.group.title })
        }
        let wanted = Set(requests.map(\.identifier))
        let stale = await notices.pending().filter { $0.hasPrefix(CalendarNotices.prefix) && !wanted.contains($0) }
        if !stale.isEmpty { notices.remove(stale) }
        for request in requests { await notices.add(request) }
    }

    /// Подписка на одно ближайшее изменение; после него подписываемся снова.
    private func observe() {
        withObservationTracking {
            _ = messages.archive
            _ = groups?.groups
            _ = store.choices
        } onChange: { [weak self] in
            Task { @MainActor in self?.observe() }
        }
        schedule()
    }

    /// Один пересчёт после паузы. Следующий ждёт окончания предыдущего.
    private func schedule() {
        let previous = waiting
        previous?.cancel()
        waiting = Task { [weak self, pause] in
            await previous?.value
            try? await Task.sleep(for: pause)
            guard !Task.isCancelled else { return }
            await self?.refresh()
        }
    }
}
