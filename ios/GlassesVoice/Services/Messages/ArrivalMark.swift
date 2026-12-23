//
//  ArrivalMark.swift
//  Inly · Сообщения
//
//  Что делает: отметка «Я дома» / «Я доехал(а)» (C-0121): вид, фраза и местное время нажатия; запись `ar` в содержимом.
//  Зачем: собеседник видит такую же карточку, а не строку текста; время показывается по часам отправителя (ADR-104).
//  Связи: protocol/e2e.md, ChatMessage, E2eContent, HistoryReader, HistoryUploader, ChatArrivalCard.
//

import Foundation

/// Отметка о прибытии.
struct ArrivalMark: Codable, Equatable {
    /// Вид отметки; значение — `k` в протоколе.
    enum Kind: String, Codable {
        /// «Я дома».
        case home
        /// «Я доехал(а)»; им же показываем неизвестный вид.
        case arrived
    }

    /// Вид: от него зависит значок.
    let kind: Kind
    /// Фраза на языке отправителя, без времени.
    let phrase: String
    /// Время нажатия ISO 8601 со смещением пояса отправителя.
    let sentAt: String

    /// Предел фразы, единиц UTF-16.
    static let phraseMax = 80

    /// Момент и пояс отправителя: пояс получателя время не меняет; nil — записано неверно.
    var moment: (date: Date, zone: TimeZone)? { Self.moment(of: sentAt) }

    /// Разбор времени нажатия; тем же видом пишется SOS (C-0117).
    static func moment(of sentAt: String) -> (date: Date, zone: TimeZone)? {
        // Секунды могут отсутствовать у чужих сборок, доли секунды не нужны.
        guard let match = sentAt.wholeMatch(of: /(\d{4}-\d{2}-\d{2}T\d{2}:\d{2})(:\d{2})?(?:\.\d+)?(Z|[+-]\d{2}:\d{2})/)
        else { return nil }
        var seconds = 0
        if match.3 != "Z" {
            let parts = match.3.dropFirst().split(separator: ":").compactMap { Int($0) }
            guard parts.count == 2, parts[0] <= 18, parts[1] < 60 else { return nil }
            seconds = (parts[0] * 3600 + parts[1] * 60) * (match.3.hasPrefix("-") ? -1 : 1)
        }
        guard let zone = TimeZone(secondsFromGMT: seconds),
              let date = formatter("yyyy-MM-dd'T'HH:mm:ss", zone).date(from: "\(match.1)\(match.2 ?? ":00")") else { return nil }
        return (date, zone)
    }

    /// Годна для карточки.
    var isValid: Bool {
        !phrase.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty && phrase.utf16.count <= Self.phraseMax && moment != nil
    }

    /// Отметка в момент `date` в поясе `zone`.
    static func at(_ kind: Kind, phrase: String, date: Date, zone: TimeZone = .current) -> ArrivalMark {
        ArrivalMark(kind: kind, phrase: phrase, sentAt: stamp(date, zone))
    }

    /// Время `date` записью ISO 8601 со смещением пояса.
    static func stamp(_ date: Date, _ zone: TimeZone) -> String {
        formatter("yyyy-MM-dd'T'HH:mm:ssxxx", zone).string(from: date)
    }

    /// Формат, не зависящий от языка и календаря телефона.
    private static func formatter(_ format: String, _ zone: TimeZone) -> DateFormatter {
        let formatter = DateFormatter()
        formatter.locale = Locale(identifier: "en_US_POSIX")
        formatter.calendar = Calendar(identifier: .gregorian)
        formatter.timeZone = zone
        formatter.dateFormat = format
        return formatter
    }
}

/// Отметка в содержимом (`ar`).
struct ArrivalContent: Codable, Equatable {
    /// Вид.
    let k: String
    /// Фраза.
    let p: String
    /// Время нажатия.
    let t: String

    /// Запись отметки.
    init(_ mark: ArrivalMark) {
        k = mark.kind.rawValue
        p = mark.phrase
        t = mark.sentAt
    }

    /// Модель; nil — поле неверное.
    var model: ArrivalMark? {
        let mark = ArrivalMark(kind: ArrivalMark.Kind(rawValue: k) ?? .arrived,
                               phrase: p.trimmingCharacters(in: .whitespacesAndNewlines), sentAt: t)
        return mark.isValid ? mark : nil
    }
}
