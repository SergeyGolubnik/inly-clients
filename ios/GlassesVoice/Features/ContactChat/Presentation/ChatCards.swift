//
//  ChatCards.swift
//  Inly · Чат с контактом
//
//  Что делает: данные карточек отметки (C-0121) и геопозиции (C-0118) по сообщению: фраза, время, подписи.
//  Зачем: экран рисует готовые строки, правила показа проверяются тестами без вью.
//  Связи: ChatMessageRow, ChatArrivalCard, ChatLocationCard, ChatLocationViewer.
//

import Foundation

/// Карточка отметки «Я дома» / «Я доехал(а)».
struct ChatArrivalUi: Equatable {
    /// Вид отметки.
    let kind: ArrivalMark.Kind
    /// Фраза отправителя.
    let phrase: String
    /// Местное время отправителя.
    let time: String

    /// Значок вида.
    var symbol: String { Self.symbol(kind) }

    /// Значок вида отметки.
    static func symbol(_ kind: ArrivalMark.Kind) -> String {
        kind == .home ? InlySymbol.home : InlySymbol.places
    }

    /// Карточка сообщения; обычное и удалённое — nil. `zone` — пояс этого телефона.
    init?(_ message: ChatMessage, zone: TimeZone = .current) {
        guard let mark = message.displayArrival, let moment = mark.moment else { return nil }
        kind = mark.kind
        phrase = mark.phrase
        time = Self.time(moment, message.createdAt, zone)
    }

    /// Время нажатия по часам отправителя.
    static func time(_ moment: (date: Date, zone: TimeZone), _ createdAt: Date, _ zone: TimeZone) -> String {
        // Отметка другого дня (долго ждала сети) показывается с датой.
        let sameDay = Self.day(moment.date, moment.zone) == Self.day(createdAt, zone)
        let style = Date.FormatStyle(date: sameDay ? .omitted : .abbreviated, time: .shortened, timeZone: moment.zone)
        let local = moment.date.formatted(style)
        // Пояс отправителя другой: без пояснения время читалось бы как местное получателя.
        let foreign = zone.secondsFromGMT(for: moment.date) != moment.zone.secondsFromGMT()
        return foreign ? L10n.Chat.arrivalLocalTime(local) : local
    }

    /// Календарный день момента в поясе.
    private static func day(_ date: Date, _ zone: TimeZone) -> DateComponents {
        var calendar = Calendar(identifier: .gregorian)
        calendar.timeZone = zone
        return calendar.dateComponents([.year, .month, .day], from: date)
    }
}

/// Карточка SOS и отбоя (C-0117).
struct ChatSosUi: Equatable {
    /// SOS или отбой.
    let kind: SosMark.Kind
    /// По этому SOS пришёл отбой.
    let ended: Bool
    /// Местное время отправителя.
    let time: String

    /// Карточка сообщения; обычное и удалённое — nil. `ended` — отбои этой ленты.
    init?(_ message: ChatMessage, ended: Set<SosMark.Side>, zone: TimeZone = .current) {
        guard let mark = message.displaySos, let moment = mark.moment else { return nil }
        kind = mark.kind
        self.ended = mark.kind == .on && ended.contains(.init(outgoing: message.outgoing, id: mark.id))
        time = ChatArrivalUi.time(moment, message.createdAt, zone)
    }
}

/// Карточка геопозиции.
struct ChatLocationUi: Equatable {
    /// Трансляция, а не разовая точка.
    let isLive: Bool
    /// Трансляция завершена.
    let ended: Bool
    /// Широта; nil — показать нечего.
    let latitude: Double?
    /// Долгота.
    let longitude: Double?
    /// Радиус точности, метры.
    let accuracy: Int?
    /// Когда получена точка.
    let at: Date
    /// Заголовок.
    let title: String
    /// Срок, свежесть и точность строками.
    let details: [String]

    /// Есть что показать на карте.
    var hasPoint: Bool { latitude != nil && longitude != nil }

    /// Точка давно не обновлялась: рисуется приглушённо.
    func isStale(_ now: Date) -> Bool { isLive && now.timeIntervalSince(at) > Self.staleSeconds }

    /// Точка старше этого — приглушённая, с.
    private static let staleSeconds: TimeInterval = 600

    /// Карточка сообщения; обычное и удалённое — nil. `authorLeft` — автора в группе больше нет: точку не показываем.
    init?(_ message: ChatMessage, authorLeft: Bool = false) {
        guard var place = message.displayLocation else { return nil }
        if authorLeft, place.isLive { place = place.finished() }
        isLive = place.isLive
        ended = place.isLive && place.ended
        latitude = place.latitude
        longitude = place.longitude
        accuracy = place.accuracy
        at = place.at
        title = place.isLive ? L10n.Chat.locationLive : L10n.Chat.locationTitle
        var lines: [String] = []
        if place.isLive, place.ended {
            lines.append(L10n.Chat.locationEnded)
        } else if place.isLive {
            if let until = place.until { lines.append(L10n.Chat.locationUntil(Self.clock(until))) }
            lines.append(L10n.Chat.locationUpdated(Self.clock(place.at)))
        }
        if !place.ended, let accuracy = place.accuracy { lines.append(L10n.Chat.locationAccuracy(accuracy)) }
        details = lines
    }

    /// Время коротко, по языку телефона.
    static func clock(_ date: Date) -> String { date.formatted(date: .omitted, time: .shortened) }
}
