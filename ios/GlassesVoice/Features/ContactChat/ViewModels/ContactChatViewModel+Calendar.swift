//
//  ContactChatViewModel+Calendar.swift
//  Inly · Экран контакта · Модель
//
//  Что делает: открывает календарь текущей группы, отправляет изменения и хранит личные напоминания.
//  Зачем: при выходе из группы нельзя продолжать правки, даже если лист уже открыт.
//  Связи: ChatCalendarSheet, MessagesService, GroupCalendar, CalendarNotifications (C-0115).
//

import Foundation

/// Календарь доступен там же, где покупки: всем участникам обычной группы.
extension ContactChatViewModel {
    /// Обновляется из той же локальной истории, что и чат.
    var calendar: GroupCalendar { GroupCalendar.from(calendarRows) }

    /// Строки истории этой группы.
    private var calendarRows: [ChatMessage] { messages?.store.messages(for: contactID) ?? [] }

    /// Напоминание о событии на этом телефоне.
    func reminder(for eventID: String) -> CalendarReminder? { reminders?.store.reminder(chat: contactID, event: eventID) }

    /// Сохранить выбор напоминания и отправить изменение, если оно есть.
    func saveEvent(_ event: CalendarEvent, change: CalendarChange?, reminder: CalendarReminder?) async {
        guard canShop else { return }
        reminders?.store.set(reminder, chat: contactID, event: event.id)
        if let change { await sendCalendar([change]) }
    }

    /// Удалить событие у всех и напоминание здесь.
    func removeEvent(_ event: CalendarEvent) async {
        guard canShop else { return }
        reminders?.store.set(nil, chat: contactID, event: event.id)
        await sendCalendar([event.remove()])
    }

    /// Предстоящие события, которых не видел последний вступивший участник. Себя не считаем.
    var missingEvents: [CalendarChange] {
        guard canShop, let joined = groupEntry?.members.filter({ !$0.me }).compactMap(\.joinedAt).max() else { return [] }
        return GroupCalendar.missing(calendarRows, joinedAt: joined, zone: .current, today: CalendarDay(Date(), zone: .current))
    }

    /// Повторить предстоящие события для новых участников.
    func shareEvents() async { await sendCalendar(missingEvents) }

    /// Ручной повтор при ошибке, не дожидаясь переподключения канала.
    func retryCalendar() async {
        guard let messages else { return }
        for id in calendar.failedIDs {
            guard canShop else { break }
            if case .network = await messages.retry(messageID: id, contactID: contactID) { break }
        }
    }

    /// Изменения сразу попадают в историю и очередь, даже без сети.
    private func sendCalendar(_ changes: [CalendarChange]) async {
        for change in changes {
            guard canShop, let messages else { return }
            _ = await messages.changeCalendar(change, to: contactID)
        }
    }
}
