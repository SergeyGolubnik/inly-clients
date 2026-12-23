//
//  CalendarEvent.swift
//  Inly · Сервисы / Календарь
//
//  Что делает: описывает событие группы и строит следующее изменение.
//  Зачем: в группу уходят только изменённые поля, иначе правка затрёт чужую.
//  Связи: GroupCalendar, CalendarChange, EventDraft, ADR-103.
//

import Foundation

/// Событие с максимальной известной версией. Заполнено ровно одно из `at` и `birthday`.
struct CalendarEvent: Identifiable, Hashable {
    /// Идентификатор события.
    let id: String
    /// Название или имя именинника.
    var title: String
    /// Момент начала, секунды Unix.
    var at: Int?
    /// Дата рождения.
    var birthday: BirthDate?
    /// Логическая версия.
    var rev: Int

    /// Местный день события. У дня рождения — ближайший, начиная с `today`.
    func day(zone: TimeZone, today: CalendarDay) -> CalendarDay {
        birthday?.next(from: today) ?? CalendarDay(Date(timeIntervalSince1970: TimeInterval(at ?? 0)), zone: zone)
    }

    /// Правка до формы; nil — ничего не изменилось.
    func edit(title: String, at: Int?, birthday: BirthDate?) -> CalendarChange? {
        let name = title.trimmingCharacters(in: .whitespacesAndNewlines)
        let moved = at != self.at || birthday != self.birthday
        guard name != self.title || moved else { return nil }
        return CalendarChange(id: id, op: CalendarChange.newID(), rev: rev + 1, title: name == self.title ? nil : name,
                              at: moved ? at : nil, birthday: moved ? birthday : nil)
    }

    /// Окончательное удаление.
    func remove() -> CalendarChange {
        CalendarChange(id: id, op: CalendarChange.newID(), rev: rev + 1, removed: true)
    }
}
