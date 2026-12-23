//
//  CalendarReminder.swift
//  Inly · Сервисы / Календарь
//
//  Что делает: перечисляет варианты личного напоминания и ключи их хранения.
//  Зачем: выбор остаётся на этом телефоне и не уходит в группу.
//  Связи: ReminderStore, ReminderPlan; значения те же, что в Kotlin.
//

import Foundation

/// Когда напомнить. Отсутствие выбора — не напоминать.
enum CalendarReminder: String, CaseIterable {
    /// В момент начала, для дня рождения — в этот день в 9:00.
    case start
    /// За час, только для обычного события.
    case hour
    /// Накануне: в то же местное время, для дня рождения — в 9:00.
    case day

    /// Ключ выбора для события чата.
    static func key(_ chat: String, _ eventID: String) -> String { chat + "|" + eventID }
}
