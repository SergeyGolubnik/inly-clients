//
//  DateShortStampTests.swift
//  Inly · Тесты утилит ядра
//
//  Что делает: проверяет `Date.shortStamp`: дата текущего года — без года («11 окт., 14:32»), прошлого — с годом.
//  Зачем: «Недавние», «Заблокированные» и лента звонков показывали «13 окт. 2026 г., 1:18» (приёмка TF-3, 13.10).
//  Связи: Date+ShortStamp.
//

import XCTest
@testable import GlassesVoice

/// Короткая метка даты для списков «Общения».
final class DateShortStampTests: XCTestCase {
    /// Григорианский календарь в UTC — результат не зависит от часового пояса машины.
    private let calendar: Calendar = {
        var calendar = Calendar(identifier: .gregorian)
        calendar.timeZone = TimeZone(identifier: "UTC") ?? .current
        return calendar
    }()

    /// Дата по компонентам в UTC.
    private func date(_ year: Int, _ month: Int, _ day: Int, _ hour: Int, _ minute: Int) -> Date {
        calendar.date(from: DateComponents(year: year, month: month, day: day, hour: hour, minute: minute)) ?? Date()
    }

    /// Текущий год — день, месяц и время без года.
    func testCurrentYearOmitsYear() {
        let stamp = date(2026, 10, 11, 14, 32).shortStamp(now: date(2026, 10, 13, 1, 18), calendar: calendar,
                                                          locale: Locale(identifier: "ru_RU"))
        XCTAssertFalse(stamp.contains("2026"), stamp)
        XCTAssertTrue(stamp.contains("14:32"), stamp)
        XCTAssertTrue(stamp.contains("11"), stamp)
    }

    /// Прошлый год — год остаётся.
    func testPastYearKeepsYear() {
        let stamp = date(2025, 12, 31, 9, 5).shortStamp(now: date(2026, 1, 2, 10, 0), calendar: calendar,
                                                        locale: Locale(identifier: "en_US"))
        XCTAssertTrue(stamp.contains("2025"), stamp)
    }
}
