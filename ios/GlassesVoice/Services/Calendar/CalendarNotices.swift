//
//  CalendarNotices.swift
//  Inly · Сервисы / Календарь
//
//  Что делает: собирает системные уведомления о событиях и ставит их в очередь iOS.
//  Зачем: напоминание должно прийти и при закрытом приложении, без сервера.
//  Связи: CalendarNotifications, ReminderPlan, PushNotificationDelegate (касание открывает группу).
//

import Foundation
import UserNotifications

/// Системная очередь уведомлений; тесты подменяют её.
struct CalendarNotices {
    /// Идентификаторы ожидающих уведомлений приложения.
    var pending: () async -> [String]
    /// Убрать из очереди.
    var remove: ([String]) -> Void
    /// Поставить в очередь или заменить уведомление с тем же идентификатором.
    var add: (UNNotificationRequest) async -> Void
    /// Уведомления разрешены.
    var isAllowed: () async -> Bool

    /// Начало идентификаторов напоминаний календаря.
    static let prefix = "calendar."
    /// Категория: при скрытом содержимом на экране блокировки видна только общая подпись.
    static let categoryID = "inly.calendar"
    /// Вид уведомления в `userInfo`.
    nonisolated static let kind = "group_calendar"

    /// Настоящий центр уведомлений.
    static let live = CalendarNotices(
        pending: { await UNUserNotificationCenter.current().pendingNotificationRequests().map(\.identifier) },
        remove: { UNUserNotificationCenter.current().removePendingNotificationRequests(withIdentifiers: $0) },
        add: { try? await UNUserNotificationCenter.current().add($0) },
        isAllowed: { await PushSystem.live.permission().isUsable }
    )

    /// Категория напоминаний.
    static var category: UNNotificationCategory {
        UNNotificationCategory(identifier: categoryID, actions: [], intentIdentifiers: [],
                               hiddenPreviewsBodyPlaceholder: L10n.Chat.calendarPrivate, options: [])
    }

    /// Запрос системе. Часы в тексте не пишем: после смены пояса при закрытом приложении они были бы неверны.
    static func request(_ plan: ReminderPlan, reminder: CalendarReminder, group: String?) -> UNNotificationRequest {
        let event = plan.event
        let content = UNMutableNotificationContent()
        content.title = event.birthday == nil ? event.title : L10n.Chat.calendarBirthdayOf(event.title)
        let when: String
        switch reminder {
        case .day: when = L10n.Chat.calendarTomorrow
        case .hour where event.birthday == nil: when = L10n.Chat.calendarInHour
        default: when = event.birthday == nil ? L10n.Chat.calendarNow : L10n.Chat.dayToday
        }
        let age = event.birthday?.age(on: plan.day).map { L10n.Chat.calendarTurns($0) }
        content.body = [when, age, group].compactMap { $0 }.joined(separator: " · ")
        content.sound = .default
        content.categoryIdentifier = categoryID
        content.threadIdentifier = plan.chat
        content.userInfo = ["inly": ["kind": kind, "group_id": GroupChat.groupID(plan.chat) ?? ""]]
        let id = prefix + CalendarReminder.key(plan.chat, event.id) + "|\(plan.day.year)"
        return UNNotificationRequest(identifier: id, content: content, trigger: trigger(plan))
    }

    /// Обычное событие — общий момент. День рождения — 9:00 по местному времени, каким бы ни стал пояс телефона.
    private static func trigger(_ plan: ReminderPlan) -> UNCalendarNotificationTrigger {
        let floating = plan.event.birthday != nil
        let zone = floating ? TimeZone.current : TimeZone(secondsFromGMT: 0) ?? .current
        let calendar = CalendarDay.gregorian(zone)
        var parts = calendar.dateComponents([.year, .month, .day, .hour, .minute, .second], from: plan.fireAt)
        parts.calendar = Calendar(identifier: .gregorian)
        if !floating { parts.timeZone = zone }
        return UNCalendarNotificationTrigger(dateMatching: parts, repeats: false)
    }
}
