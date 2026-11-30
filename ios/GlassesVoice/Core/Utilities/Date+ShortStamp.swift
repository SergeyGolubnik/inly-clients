//
//  Date+ShortStamp.swift
//  Inly · Ядро: утилиты (iPhone)
//
//  Что делает: `shortStamp(now:)` — «13 окт., 1:18» / «Oct 13, 1:18 AM» для дат текущего года и с годом — для прошлых.
//  Зачем: «Недавние», «Заблокированные», лента звонков чата и строки контактов показывали «13 окт. 2026 г., 1:18» —
//  план «Общение» §5 сценарий 8: «11 окт., 14:32» (приёмка TF-3, 13.10).
//  Связи: RecentCallRowModel, ContactRowModel, ChatTimelineItem, BlockedContactsViewModel; тесты DateShortStampTests.
//

import Foundation

/// Короткая метка даты для списков «Общения».
extension Date {
    /// Короткая метка «день месяц, время»; год — только если дата не из текущего года (по календарю `calendar`).
    func shortStamp(now: Date = Date(), calendar: Calendar = .current, locale: Locale = .current) -> String {
        // Год текущий — без года, как в мессенджерах.
        let sameYear = calendar.component(.year, from: self) == calendar.component(.year, from: now)
        // Формат по языку устройства (порядок дня и месяца, 12/24 ч — системные).
        let style = sameYear
            ? Date.FormatStyle(locale: locale, calendar: calendar, timeZone: calendar.timeZone).day().month(.abbreviated).hour().minute()
            : Date.FormatStyle(locale: locale, calendar: calendar, timeZone: calendar.timeZone).day().month(.abbreviated).year().hour().minute()
        return formatted(style)
    }
}
