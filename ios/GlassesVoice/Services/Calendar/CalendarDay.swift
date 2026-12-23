//
//  CalendarDay.swift
//  Inly · Сервисы / Календарь
//
//  Что делает: хранит календарный день без времени и пояса и считает дни по григорианскому календарю.
//  Зачем: системный календарь телефона может быть буддийским или исламским, а общая дата у всех одна.
//  Связи: BirthDate, CalendarEvent, ReminderPlan; на Android — java.time.LocalDate.
//

import Foundation

/// День года без времени.
struct CalendarDay: Hashable, Comparable {
    /// Год.
    let year: Int
    /// Месяц 1…12.
    let month: Int
    /// День месяца.
    let day: Int

    /// День из чисел, без проверки.
    init(year: Int, month: Int, day: Int) {
        self.year = year
        self.month = month
        self.day = day
    }

    /// Местный день момента `date` в поясе `zone`.
    init(_ date: Date, zone: TimeZone) {
        let parts = Self.gregorian(zone).dateComponents([.year, .month, .day], from: date)
        self.init(year: parts.year ?? 1970, month: parts.month ?? 1, day: parts.day ?? 1)
    }

    /// Такой день есть в календаре.
    var exists: Bool {
        (1...12).contains(month) && day >= 1 && day <= Self.length(year: year, month: month)
    }

    /// День через `days` суток.
    func adding(_ days: Int) -> CalendarDay {
        let utc = TimeZone(secondsFromGMT: 0) ?? .current
        let noon = date(hour: 12, zone: utc)
        return CalendarDay(Self.gregorian(utc).date(byAdding: .day, value: days, to: noon) ?? noon, zone: utc)
    }

    /// Момент местного времени этого дня. Пропущенный весной час сдвигается вперёд.
    func date(hour: Int, zone: TimeZone) -> Date {
        let parts = DateComponents(year: year, month: month, day: day, hour: hour)
        return Self.gregorian(zone).date(from: parts) ?? Date(timeIntervalSince1970: 0)
    }

    /// Сортировка по порядку дней.
    static func < (lhs: CalendarDay, rhs: CalendarDay) -> Bool {
        (lhs.year, lhs.month, lhs.day) < (rhs.year, rhs.month, rhs.day)
    }

    /// Дней в месяце.
    static func length(year: Int, month: Int) -> Int {
        switch month {
        case 2: return year % 4 == 0 && (year % 100 != 0 || year % 400 == 0) ? 29 : 28
        case 4, 6, 9, 11: return 30
        default: return 31
        }
    }

    /// Григорианский календарь пояса, независимо от настроек телефона.
    static func gregorian(_ zone: TimeZone) -> Calendar {
        var calendar = Calendar(identifier: .gregorian)
        calendar.timeZone = zone
        return calendar
    }
}
