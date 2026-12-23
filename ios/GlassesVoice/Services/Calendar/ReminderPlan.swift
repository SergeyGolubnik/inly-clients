//
//  ReminderPlan.swift
//  Inly · Сервисы / Календарь
//
//  Что делает: рассчитывает ближайшие напоминания по выбору на этом телефоне.
//  Зачем: iOS показывает уведомления сама, приложению нужно заранее отдать ей точный список.
//  Связи: CalendarNotifications, ReminderStore, GroupCalendar, ADR-103.
//

import Foundation

/// Одно будущее напоминание.
struct ReminderPlan: Equatable {
    /// Сколько уведомлений ставим: система хранит не больше 64 на приложение.
    static let limit = 40
    /// Час напоминания о дне рождения.
    static let morning = 9
    /// Ключ чата группы.
    let chat: String
    /// Событие в текущем состоянии.
    let event: CalendarEvent
    /// Местный день события.
    let day: CalendarDay
    /// Когда показать.
    let fireAt: Date

    /// Напоминания для действующих групп `active`. Прошедшие моменты выпадают: событие человек уже видел в приложении.
    static func all(chats: [String: [ChatMessage]], choices: [String: CalendarReminder], active: Set<String>,
                    now: Date, zone: TimeZone) -> [ReminderPlan] {
        // Без выбора историю не читаем.
        let used = Set(choices.keys.compactMap { $0.split(separator: "|").first.map(String.init) })
        let plans = active.intersection(used).flatMap { chat in
            GroupCalendar.from(chats[chat] ?? []).events.flatMap { event -> [ReminderPlan] in
                guard let reminder = choices[CalendarReminder.key(chat, event.id)] else { return [] }
                return moments(event, reminder, now: now, zone: zone)
                    .map { ReminderPlan(chat: chat, event: event, day: $0.day, fireAt: $0.fireAt) }
            }
        }
        return Array(plans.filter { $0.fireAt > now }.sorted { ($0.fireAt, $0.event.id) < ($1.fireAt, $1.event.id) }.prefix(limit))
    }

    /// Моменты одного события. У дня рождения берём ближайший и следующий год.
    private static func moments(_ event: CalendarEvent, _ reminder: CalendarReminder, now: Date,
                                zone: TimeZone) -> [(day: CalendarDay, fireAt: Date)] {
        guard let birthday = event.birthday else {
            guard let at = event.at else { return [] }
            let start = Date(timeIntervalSince1970: TimeInterval(at))
            let fire: Date
            switch reminder {
            case .start: fire = start
            case .hour: fire = start.addingTimeInterval(-3600)
            // То же местное время накануне, даже при переводе часов.
            case .day: fire = CalendarDay.gregorian(zone).date(byAdding: .day, value: -1, to: start) ?? start
            }
            return [(CalendarDay(start, zone: zone), fire)]
        }
        let first = birthday.next(from: CalendarDay(now, zone: zone))
        return [first, birthday.next(from: first.adding(1))].map { day in
            (day, day.adding(reminder == .day ? -1 : 0).date(hour: morning, zone: zone))
        }
    }
}
