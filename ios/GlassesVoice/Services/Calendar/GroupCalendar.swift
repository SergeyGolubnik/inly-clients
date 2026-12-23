//
//  GroupCalendar.swift
//  Inly · Сервисы / Календарь
//
//  Что делает: сводит изменения календаря одной группы независимо от порядка их доставки.
//  Зачем: у всей семьи должен получиться один календарь, даже если правили без сети.
//  Связи: ChatMessage.cal, CalendarEvent, ChatCalendarSheet, ADR-103.
//

import Foundation

/// Календарь и состояние его очереди, включая ещё не отправленные удаления.
struct GroupCalendar: Equatable {
    /// Все известные события.
    let events: [CalendarEvent]
    /// Есть неотправленные изменения.
    let pending: Bool
    /// Идентификаторы строк для ручного повтора.
    let failedIDs: [String]

    /// Сборка из локальной истории одной группы.
    static func from(_ messages: [ChatMessage]) -> GroupCalendar {
        let rows = messages.filter { !$0.deleted && $0.cal != nil }
        let events = Dictionary(grouping: rows.compactMap(\.cal), by: \.id).values.compactMap(resolve)
        let pending = rows.filter { $0.outgoing && $0.delivery != .sent }
        return GroupCalendar(events: events.sorted { $0.id < $1.id }, pending: !pending.isEmpty,
                             failedIDs: pending.filter { $0.delivery == .failed }.map(\.id))
    }

    /// Сегодня и позже, ближайшие первыми. В одном дне дни рождения выше.
    func upcoming(zone: TimeZone, today: CalendarDay) -> [CalendarEvent] {
        events.map { (event: $0, day: $0.day(zone: zone, today: today)) }
            .filter { $0.day >= today }
            .sorted { ($0.day, $0.event.at ?? 0, $0.event.title, $0.event.id) < ($1.day, $1.event.at ?? 0, $1.event.title, $1.event.id) }
            .map(\.event)
    }

    /// Прошедшие обычные события, недавние первыми.
    func past(zone: TimeZone, today: CalendarDay) -> [CalendarEvent] {
        events.filter { $0.day(zone: zone, today: today) < today }
            .sorted { (-($0.at ?? 0), $0.title, $0.id) < (-($1.at ?? 0), $1.title, $1.id) }
    }

    /// Операции предстоящих событий, которых не видел вступивший в `joinedAt`. Повторяем выигравшие операции дословно:
    /// у остальных итог не меняется, а одновременная правка не теряется.
    static func missing(_ messages: [ChatMessage], joinedAt: Int, zone: TimeZone, today: CalendarDay) -> [CalendarChange] {
        let rows = messages.filter { !$0.deleted && $0.cal != nil }
        // Повтор, который уже отправлен или стоит в очереди, делает операцию известной новичку.
        let known = Set(rows.filter { Int($0.createdAt.timeIntervalSince1970) > joinedAt }.compactMap(\.cal?.op))
        let changes = Dictionary(grouping: rows.compactMap(\.cal), by: \.id)
        return from(messages).upcoming(zone: zone, today: today)
            .flatMap { winners(changes[$0.id] ?? []) }
            .filter { !known.contains($0.op) }
    }

    /// Равные версии различаем по идентификатору действия, без часов устройства.
    private static func earlier(_ lhs: CalendarChange, _ rhs: CalendarChange) -> Bool { (lhs.rev, lhs.op) < (rhs.rev, rhs.op) }

    /// Действия, определяющие название и дату.
    private static func winners(_ changes: [CalendarChange]) -> [CalendarChange] {
        let title = changes.filter { $0.title != nil }.max(by: earlier)
        let date = changes.filter(\.hasDate).max(by: earlier)
        return title?.op == date?.op ? [title].compactMap { $0 } : [title, date].compactMap { $0 }
    }

    /// Удаление имеет приоритет даже перед запоздалой правкой. Название и дата выбираются независимо.
    private static func resolve(_ changes: [CalendarChange]) -> CalendarEvent? {
        guard !changes.contains(where: { $0.removed == true }),
              let title = changes.filter({ $0.title != nil }).max(by: earlier)?.title,
              let date = changes.filter(\.hasDate).max(by: earlier) else { return nil }
        return CalendarEvent(id: date.id, title: title, at: date.at, birthday: date.birthday, rev: changes.map(\.rev).max() ?? 1)
    }
}
