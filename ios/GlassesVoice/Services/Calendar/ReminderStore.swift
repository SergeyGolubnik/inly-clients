//
//  ReminderStore.swift
//  Inly · Сервисы / Календарь
//
//  Что делает: хранит выбор напоминаний о событиях на этом телефоне.
//  Зачем: напоминание личное: группа о нём не знает, при переносе истории оно не передаётся (ADR-103).
//  Связи: CalendarNotifications, ContactChatViewModel+Calendar, StorageKeys.Defaults.calendarReminders.
//

import Foundation
import Observation

/// Выбор напоминаний: ключ чата и события → вариант.
@MainActor
@Observable
final class ReminderStore {
    /// Хранилище настроек.
    @ObservationIgnored private let defaults: UserDefaults
    /// Все выбранные напоминания.
    private(set) var choices: [String: CalendarReminder]

    /// Читает сохранённый выбор, неизвестные записи пропускает.
    init(defaults: UserDefaults) {
        self.defaults = defaults
        choices = (defaults.dictionary(forKey: StorageKeys.Defaults.calendarReminders) as? [String: String] ?? [:])
            .compactMapValues(CalendarReminder.init(rawValue:))
    }

    /// Выбор для события; nil — не напоминать.
    func reminder(chat: String, event: String) -> CalendarReminder? { choices[CalendarReminder.key(chat, event)] }

    /// Запомнить выбор.
    func set(_ reminder: CalendarReminder?, chat: String, event: String) {
        choices[CalendarReminder.key(chat, event)] = reminder
        save()
    }

    /// Убрать напоминания чата после выхода из группы.
    func forget(chat: String) {
        choices = choices.filter { !$0.key.hasPrefix(CalendarReminder.key(chat, "")) }
        save()
    }

    /// Убрать всё после удаления данных.
    func reset() {
        choices = [:]
        save()
    }

    /// Запись одной операцией.
    private func save() {
        defaults.set(choices.mapValues(\.rawValue), forKey: StorageKeys.Defaults.calendarReminders)
    }
}
