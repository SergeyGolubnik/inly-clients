//
//  SosMark.swift
//  Inly · Сообщения
//
//  Что делает: SOS и отбой (C-0117): вид, номер и местное время нажатия; запись `sos` в содержимом.
//  Зачем: собеседник видит карточку, а отбой с тем же номером показывает прежний SOS отменённым (ADR-108).
//  Связи: protocol/e2e.md, ChatMessage, E2eContent, HistoryReader, HistoryUploader, SosService, ChatSosCard.
//

import Foundation

/// SOS или отбой.
struct SosMark: Codable, Equatable {
    /// Вид; значение — `k` в протоколе и открытое поле `sos`.
    enum Kind: String, Codable {
        /// Нужна помощь.
        case on
        /// Отбой.
        case off
    }

    /// Одна сторона и номер: свой отбой чужой SOS не отменяет.
    struct Side: Hashable {
        /// Моё сообщение.
        let outgoing: Bool
        /// Номер SOS.
        let id: String
    }

    /// Вид.
    let kind: Kind
    /// Номер этого SOS, один во всех чатах и в отбое.
    let id: String
    /// Время нажатия ISO 8601 со смещением пояса отправителя.
    let sentAt: String

    /// Момент и пояс отправителя; nil — записано неверно.
    var moment: (date: Date, zone: TimeZone)? { ArrivalMark.moment(of: sentAt) }

    /// Годен для карточки.
    var isValid: Bool { UUID(uuidString: id) != nil && moment != nil }

    /// Отметка вида `kind` с номером `id` в момент `date`.
    static func at(_ kind: Kind, id: String, date: Date, zone: TimeZone = .current) -> SosMark {
        SosMark(kind: kind, id: id.lowercased(), sentAt: ArrivalMark.stamp(date, zone))
    }

    /// Номера SOS, которым в ленте есть отбой той же стороны.
    static func ended(_ messages: [ChatMessage]) -> Set<Side> {
        Set(messages.compactMap { message in
            message.displaySos.flatMap { $0.kind == .off ? Side(outgoing: message.outgoing, id: $0.id) : nil }
        })
    }
}

/// SOS в содержимом (`sos`).
struct SosContent: Codable, Equatable {
    /// Вид.
    let k: String
    /// Номер.
    let i: String
    /// Время нажатия.
    let t: String

    /// Запись отметки.
    init(_ mark: SosMark) {
        k = mark.kind.rawValue
        i = mark.id
        t = mark.sentAt
    }

    /// Модель; nil — поле неверное или вид неизвестен: остаётся запасной текст.
    var model: SosMark? {
        guard let kind = SosMark.Kind(rawValue: k) else { return nil }
        let mark = SosMark(kind: kind, id: i.lowercased(), sentAt: t)
        return mark.isValid ? mark : nil
    }
}
