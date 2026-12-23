//
//  ChatLocation.swift
//  Inly · Сообщения
//
//  Что делает: геопозиция сообщения (C-0118): разовая точка или трансляция со сроком; запись `loc` в содержимом.
//  Зачем: координаты живут только в шифрованном содержимом и стираются с устройства, когда трансляция кончилась (ADR-105).
//  Связи: protocol/e2e.md, ChatMessage, E2eContent, LiveLocationController, HistoryReader, HistoryUploader.
//

import Foundation

/// Геопозиция.
struct ChatLocation: Codable, Equatable {
    /// Широта; nil — координаты стёрты.
    var latitude: Double?
    /// Долгота; nil — координаты стёрты.
    var longitude: Double?
    /// Радиус точности, метры; nil — неизвестен.
    var accuracy: Int?
    /// Когда получена точка.
    var at: Date
    /// Срок трансляции, секунды; nil — разовая точка.
    var liveSeconds: Int?
    /// Когда трансляция кончится по часам этого устройства; в конверт не пишется.
    var until: Date?
    /// Трансляция завершена.
    var ended = false

    /// Сроки трансляции на выбор, секунды: 15 минут, 1 час, 8 часов.
    static let durations = [900, 3_600, 28_800]
    /// Самый долгий срок, секунды.
    static let maxSeconds = 28_800
    /// Наибольший радиус точности, метры.
    static let maxAccuracy = 100_000

    /// Трансляция, а не разовая точка.
    var isLive: Bool { liveSeconds != nil }

    /// Есть что показать на карте.
    var hasPoint: Bool { latitude != nil && longitude != nil }

    /// Трансляция идёт в момент `now`.
    func isRunning(_ now: Date) -> Bool { isLive && !ended && (until.map { $0 > now } ?? true) }

    /// Пора завершить: срок вышел, а координаты ещё на устройстве.
    func isOverdue(_ now: Date) -> Bool { isLive && !ended && (until.map { $0 <= now } ?? false) }

    /// Срок трансляции прошёл, пусть даже карточка уже завершена.
    func isOver(_ now: Date) -> Bool { isLive && (until.map { $0 <= now } ?? false) }

    /// Срок для отправки: получатель считает его от времени сервера, ожидание в очереди вычитается.
    func remaining(_ now: Date) -> ChatLocation {
        guard let liveSeconds, let until else { return self }
        var copy = self
        copy.liveSeconds = min(max(Int(until.timeIntervalSince(now)), 1), liveSeconds)
        return copy
    }

    /// Завершённая трансляция без координат.
    func finished() -> ChatLocation {
        var copy = self
        copy.latitude = nil
        copy.longitude = nil
        copy.accuracy = nil
        copy.ended = true
        return copy
    }

    /// Срок — от времени сервера `createdAt`: общие часы для всех получателей.
    func started(_ createdAt: Date) -> ChatLocation {
        guard until == nil, let liveSeconds else { return self }
        var copy = self
        copy.until = createdAt.addingTimeInterval(TimeInterval(liveSeconds))
        return copy
    }

    /// Новая точка `next` той же трансляции: конец окончателен, старая точка новую не заменяет, срок прежний.
    func updated(by next: ChatLocation) -> ChatLocation {
        guard isLive, !ended, next.isLive else { return self }
        if next.ended { return finished() }
        guard next.at >= at else { return self }
        var copy = next
        copy.liveSeconds = liveSeconds
        copy.until = until ?? next.until
        return copy
    }

    /// Координаты в пределах WGS 84.
    static func isPoint(_ latitude: Double, _ longitude: Double) -> Bool {
        (-90...90).contains(latitude) && (-180...180).contains(longitude)
    }

    /// Округление до 5 знаков (около метра).
    static func rounded(_ value: Double) -> Double { (value * 100_000).rounded() / 100_000 }
}

/// Геопозиция в содержимом (`loc`).
struct LocationContent: Codable, Equatable {
    /// Трансляция (`live`).
    struct Live: Codable, Equatable {
        /// Срок, секунды.
        let d: Int
        /// Завершена.
        var end: Bool?
    }

    /// Широта.
    var lat: Double?
    /// Долгота.
    var lon: Double?
    /// Точность, метры.
    var acc: Int?
    /// Когда получена точка, секунды Unix.
    let at: Int
    /// Трансляция; нет — разовая точка.
    var live: Live?

    /// Запись для конверта: координаты округлены, местного срока нет.
    init(_ location: ChatLocation) {
        lat = location.latitude.map(ChatLocation.rounded)
        lon = location.longitude.map(ChatLocation.rounded)
        acc = location.accuracy
        at = Int(location.at.timeIntervalSince1970)
        live = location.liveSeconds.map { Live(d: $0, end: location.ended ? true : nil) }
    }

    /// Запись для пакета истории: живая точка не переносится (history-package.md).
    static func packed(_ location: ChatLocation) -> LocationContent {
        LocationContent(location.isLive ? location.finished() : location)
    }

    /// Модель; nil — поле неверное.
    var model: ChatLocation? {
        let ended = live?.end == true
        guard at > 0, live.map({ (1...ChatLocation.maxSeconds).contains($0.d) }) ?? true else { return nil }
        var result = ChatLocation(at: Date(timeIntervalSince1970: TimeInterval(at)), liveSeconds: live?.d, ended: ended)
        guard !ended else { return result }
        guard let lat, let lon, ChatLocation.isPoint(lat, lon) else { return nil }
        result.latitude = lat
        result.longitude = lon
        result.accuracy = acc.flatMap { (0...ChatLocation.maxAccuracy).contains($0) ? $0 : nil }
        return result
    }
}

/// Новая точка или конец своей трансляции.
struct LocationUpdate: Equatable {
    /// Id сообщения на сервере.
    let id: String
    /// Ключ идемпотентности сообщения.
    let clientID: String
    /// Чат.
    let contactID: String
    /// Запасной текст.
    let text: String
    /// Точка или конец.
    let location: ChatLocation
    /// Состав группы при начале (`member_id`); nil — личный чат.
    let members: Set<String>?
}
