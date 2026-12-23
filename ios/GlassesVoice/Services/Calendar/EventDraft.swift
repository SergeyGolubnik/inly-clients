//
//  EventDraft.swift
//  Inly · Сервисы / Календарь
//
//  Что делает: держит незаконченную форму события и строит из неё изменение.
//  Зачем: неизменённое время нельзя пересчитывать: осенью один и тот же час бывает дважды.
//  Связи: ChatCalendarForm, CalendarEvent, CalendarChange.
//

import Foundation

/// Форма события. Время хранится моментом: выбор даты и часов ведёт системный DatePicker.
struct EventDraft: Equatable {
    /// Событие, открытое для правки; nil — новое.
    let source: CalendarEvent?
    /// День рождения, а не обычное событие.
    var isBirthday: Bool
    /// Название или имя.
    var title: String
    /// Начало обычного события.
    var start: Date
    /// Месяц и день рождения; год — отдельно.
    var birthday: BirthDate?

    /// Новое событие на ближайший целый час.
    init(now: Date, zone: TimeZone) {
        source = nil
        isBirthday = false
        title = ""
        let hour = CalendarDay.gregorian(zone).dateInterval(of: .hour, for: now)
        start = hour?.end ?? now
        birthday = nil
    }

    /// Правка события.
    init(_ event: CalendarEvent, now: Date) {
        source = event
        isBirthday = event.birthday != nil
        title = event.title
        start = event.at.map { Date(timeIntervalSince1970: TimeInterval($0)) } ?? now
        birthday = event.birthday
    }

    /// Готовый итог; nil — форма не заполнена. `current` — то же событие сейчас: его версия могла вырасти.
    func save(current: CalendarEvent? = nil) -> (event: CalendarEvent, change: CalendarChange?)? {
        let name = title.trimmingCharacters(in: .whitespacesAndNewlines)
        // Поля другого вида события в изменение не попадают. Секунды в форме не видны, их не добавляем.
        let moment = isBirthday ? nil : source?.at.flatMap { $0 == seconds ? $0 : nil } ?? seconds - seconds % 60
        let date = isBirthday ? birthday : nil
        guard moment != nil || date != nil else { return nil }
        guard var known = source else {
            guard let change = CalendarChange.add(name, at: moment, birthday: date).normalized else { return nil }
            return (CalendarEvent(id: change.id, title: name, at: moment, birthday: date, rev: 1), change)
        }
        known.rev = max(known.rev, current?.rev ?? 0)
        let change = known.edit(title: name, at: moment, birthday: date)
        if let change, change.normalized == nil { return nil }
        return (CalendarEvent(id: known.id, title: name, at: moment, birthday: date, rev: change?.rev ?? known.rev), change)
    }

    /// Начало в секундах Unix.
    private var seconds: Int { Int(start.timeIntervalSince1970) }
}
