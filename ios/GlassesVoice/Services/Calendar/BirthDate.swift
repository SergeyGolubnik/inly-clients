//
//  BirthDate.swift
//  Inly · Сервисы / Календарь
//
//  Что делает: хранит месяц, день и необязательный год рождения и находит ближайший день рождения.
//  Зачем: календарная дата не должна сдвигаться при смене часового пояса (ADR-103).
//  Связи: CalendarChange, CalendarEvent, поле bday в groups.md.
//

import Foundation

/// Дата рождения без времени и пояса. Имена полей — из контракта.
struct BirthDate: Codable, Hashable {
    /// Допустимые годы рождения.
    static let years = 1900...2100
    /// Месяц 1…12.
    let month: Int
    /// День месяца, 29 февраля допустимо.
    let day: Int
    /// Год рождения; nil — не указан.
    var year: Int?

    /// Поля `bday`.
    enum CodingKeys: String, CodingKey {
        /// Месяц.
        case month = "m"
        /// День.
        case day = "d"
        /// Год.
        case year = "y"
    }

    /// Дата существует, с годом проверяем и високосность.
    var isValid: Bool {
        guard year.map(Self.years.contains) ?? true else { return false }
        return CalendarDay(year: year ?? 2000, month: month, day: day).exists
    }

    /// День рождения 29 февраля.
    var isLeapDay: Bool { month == 2 && day == 29 }

    /// Когда отмечаем в году `year`. 29 февраля в невисокосный год — 28 февраля.
    func inYear(_ year: Int) -> CalendarDay {
        CalendarDay(year: year, month: month, day: min(day, CalendarDay.length(year: year, month: month)))
    }

    /// Ближайший день рождения, начиная с `from` включительно.
    func next(from: CalendarDay) -> CalendarDay {
        let this = inYear(from.year)
        return this < from ? inYear(from.year + 1) : this
    }

    /// Сколько исполняется в день `day`; nil — год не указан или возраст ещё не наступил.
    func age(on day: CalendarDay) -> Int? {
        year.map { day.year - $0 }.flatMap { $0 > 0 ? $0 : nil }
    }
}
