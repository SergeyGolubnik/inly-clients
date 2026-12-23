//
//  CalendarChange.swift
//  Inly · Сервисы / Календарь
//
//  Что делает: задаёт допустимые изменения календаря группы и проверяет их формат.
//  Зачем: перенос времени и новое название, сделанные одновременно, должны сохраниться оба.
//  Связи: ChatMessage.cal, E2eContent, history-package.md, ADR-103.
//

import Foundation

/// Изменение названия и/или даты события либо удаление. При повторной отправке сохраняются оба UUID и версия.
struct CalendarChange: Codable, Hashable {
    /// Ограничение названия в единицах UTF-16.
    static let maxTitle = 120
    /// Допустимый момент начала: до последней секунды 2099 года UTC.
    static let moments = 1...4_102_444_799
    /// Идентификатор события.
    let id: String
    /// Идентификатор действия.
    let op: String
    /// Логическая версия события без привязки к часам устройства.
    let rev: Int
    /// Новое название.
    var title: String?
    /// Момент начала обычного события, секунды Unix.
    var at: Int?
    /// Дата рождения вместо момента.
    var birthday: BirthDate?
    /// Удаление всегда окончательно для этого id.
    var removed: Bool?

    /// Поля `cal`.
    enum CodingKeys: String, CodingKey {
        /// Под своими именами.
        case id, op, rev, title, at, removed
        /// Дата рождения.
        case birthday = "bday"
    }

    /// Действие меняет дату.
    var hasDate: Bool { at != nil || birthday != nil }

    /// Только корректные действия участвуют в расчёте; у названия обрезаны пробелы.
    var normalized: CalendarChange? {
        guard UUID(uuidString: id)?.uuidString.lowercased() == id,
              UUID(uuidString: op)?.uuidString.lowercased() == op, (1...1_000_000_000).contains(rev),
              at == nil || birthday == nil, at.map(Self.moments.contains) ?? true, birthday?.isValid ?? true else { return nil }
        if let removed { return removed && rev > 1 && title == nil && !hasDate ? self : nil }
        guard rev == 1 ? title != nil && hasDate : title != nil || hasDate else { return nil }
        var result = self
        if let title {
            let trimmed = title.trimmingCharacters(in: .whitespacesAndNewlines)
            guard !trimmed.isEmpty, trimmed.utf16.count <= Self.maxTitle else { return nil }
            result.title = trimmed
        }
        return result
    }

    /// Новое событие или день рождения.
    static func add(_ title: String, at: Int? = nil, birthday: BirthDate? = nil) -> CalendarChange {
        CalendarChange(id: newID(), op: newID(), rev: 1, title: title.trimmingCharacters(in: .whitespacesAndNewlines),
                       at: at, birthday: birthday)
    }

    /// Случайный идентификатор в нижнем регистре.
    static func newID() -> String { UUID().uuidString.lowercased() }
}
