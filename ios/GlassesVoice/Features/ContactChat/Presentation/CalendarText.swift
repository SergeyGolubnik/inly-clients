//
//  CalendarText.swift
//  Inly · Экран контакта · Представление
//
//  Что делает: пишет дату и время события по языку и поясу телефона.
//  Зачем: каждый участник видит событие по своему времени, а дату рождения — одинаково.
//  Связи: ChatCalendarSheet, ChatCalendarForm, CalendarEvent.
//

import Foundation

/// Подписи событий.
enum CalendarText {
    /// «Сегодня, 18:00» либо «24 дек. · День рождения · Исполняется 40».
    static func details(_ event: CalendarEvent, zone: TimeZone, today: CalendarDay) -> String {
        let day = event.day(zone: zone, today: today)
        let date = title(day, today: today)
        guard let birthday = event.birthday else {
            var style = Date.FormatStyle(date: .omitted, time: .shortened)
            style.timeZone = zone
            return date + ", " + Date(timeIntervalSince1970: TimeInterval(event.at ?? 0)).formatted(style)
        }
        return [date, L10n.Chat.calendarBirthday, birthday.age(on: day).map { L10n.Chat.calendarTurns($0) }]
            .compactMap { $0 }.joined(separator: " · ")
    }

    /// «Сегодня», «чт, 24 дек.» или с годом, если он другой.
    static func title(_ day: CalendarDay, today: CalendarDay) -> String {
        if day == today { return L10n.Chat.dayToday }
        let zone = TimeZone(secondsFromGMT: 0) ?? .current
        var style = Date.FormatStyle(timeZone: zone).weekday(.abbreviated).day().month(.abbreviated)
        if day.year != today.year { style = style.year() }
        style.calendar = CalendarDay.gregorian(zone)
        return day.date(hour: 12, zone: zone).formatted(style)
    }

    /// Названия месяцев языка телефона.
    static func months(_ locale: Locale = .current) -> [String] {
        var calendar = CalendarDay.gregorian(.current)
        // У календаря, созданного по идентификатору, языка нет: вместо названий он отдаёт «M12» (ERR-0366).
        calendar.locale = locale
        return calendar.standaloneMonthSymbols
    }

    /// Подпись варианта напоминания. У дня рождения вместо времени начала утро.
    static func reminder(_ value: CalendarReminder?, isBirthday: Bool) -> String {
        switch value {
        case nil: return L10n.Chat.calendarReminderNone
        case .day: return isBirthday ? L10n.Chat.calendarBirthdayDay : L10n.Chat.calendarReminderDay
        case .hour where !isBirthday: return L10n.Chat.calendarReminderHour
        case .start where !isBirthday: return L10n.Chat.calendarReminderStart
        default: return L10n.Chat.calendarBirthdayStart
        }
    }
}
