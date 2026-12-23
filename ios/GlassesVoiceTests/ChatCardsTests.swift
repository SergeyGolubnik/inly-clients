//
//  ChatCardsTests.swift
//  Inly · Тесты
//
//  Что делает: проверяет отметку, геопозицию, их поля в конверте и карточки (C-0121, C-0118); снимает карточки.
//  Зачем: человек видит время отправителя и честную свежесть точки, а координаты не остаются после конца.
//  Связи: ArrivalMark, ChatLocation, ChatArrivalUi, ChatLocationUi, ChatMessageRow, ChatTimelineBuilder.
//

import SwiftUI
import XCTest
@testable import GlassesVoice

/// Тесты карточек.
@MainActor
final class ChatCardsTests: XCTestCase {
    /// 22.12.2026 18:05:00 UTC.
    private let moment = Date(timeIntervalSince1970: 1_797_962_700)

    /// Сообщение с карточкой.
    private func message(outgoing: Bool = false, mark: ArrivalMark? = nil, place: ChatLocation? = nil,
                         member: String? = nil) -> ChatMessage {
        ChatMessage(id: "m", clientID: outgoing ? "c" : nil, contactID: "a", outgoing: outgoing, text: "запасной", createdAt: moment,
                    senderMemberID: member, arrivalMark: mark, location: place)
    }

    /// Строка ленты.
    private func row(_ message: ChatMessage, left: Bool = false) -> ChatMessageRow {
        ChatMessageRow(message: message, peerName: "Anna", replied: nil, authorLeft: left)
    }

    /// Идущая трансляция.
    private var live: ChatLocation {
        ChatLocation(latitude: 52.51627, longitude: 13.3777, accuracy: 12, at: moment, liveSeconds: 900, until: moment.addingTimeInterval(900))
    }

    /// Время записи — с секундами и поясом; неизвестный вид читается, мусор отбрасывается.
    func testMarkRoundTrip() throws {
        let zone = try XCTUnwrap(TimeZone(secondsFromGMT: 10_800))
        let mark = ArrivalMark.at(.home, phrase: "Я дома", date: moment, zone: zone)
        XCTAssertTrue(mark.sentAt.hasSuffix(":00+03:00"), mark.sentAt)
        XCTAssertEqual(mark.moment?.date, moment)
        XCTAssertEqual(mark.moment?.zone.secondsFromGMT(), 10_800)
        XCTAssertEqual(ArrivalContent(mark).model, mark)
        func content(_ json: String) throws -> ArrivalMark? {
            try JSONDecoder().decode(ArrivalContent.self, from: Data(json.utf8)).model
        }
        XCTAssertEqual(try content(#"{"k":"later","p":"Hi","t":"2026-12-22T18:05:00Z"}"#)?.kind, .arrived)
        XCTAssertNil(try content(#"{"k":"home","p":"  ","t":"2026-12-22T18:05:00Z"}"#))
        XCTAssertNil(try content(#"{"k":"home","p":"Hi","t":"вчера"}"#))
        XCTAssertNil(try content("{\"k\":\"home\",\"p\":\"\(String(repeating: "я", count: 81))\",\"t\":\"2026-12-22T18:05:00Z\"}"))
    }

    /// Карточка показывает время в поясе отправителя и говорит об этом, если пояс другой.
    func testArrivalUsesSenderTime() throws {
        let berlin = try XCTUnwrap(TimeZone(secondsFromGMT: 3_600))
        let tokyo = try XCTUnwrap(TimeZone(secondsFromGMT: 32_400))
        let message = message(mark: .at(.home, phrase: "Ich bin zu Hause", date: moment, zone: berlin))
        let same = try XCTUnwrap(ChatArrivalUi(message, zone: berlin))
        XCTAssertEqual(same.symbol, InlySymbol.home)
        XCTAssertTrue(same.time.contains("05"))
        let foreign = try XCTUnwrap(ChatArrivalUi(message, zone: tokyo))
        XCTAssertNotEqual(same.time, foreign.time)
        XCTAssertNil(ChatArrivalUi(self.message()))
    }

    /// Карточка вместо текста; править и пересылать нельзя, скопировать отметку можно, координаты — нет.
    func testCardsReplaceText() {
        let mark = row(message(outgoing: true, mark: .at(.arrived, phrase: "Я доехала", date: moment)))
        XCTAssertNotNil(mark.arrival)
        XCTAssertTrue(mark.text.isEmpty)
        XCTAssertFalse(mark.canEdit)
        XCTAssertFalse(mark.canForward)
        XCTAssertNotNil(mark.copyText)
        let place = row(message(outgoing: true, place: live))
        XCTAssertEqual(place.location?.hasPoint, true)
        XCTAssertFalse(place.canEdit)
        XCTAssertFalse(place.canForward)
        XCTAssertNil(place.copyText)
        XCTAssertNotNil(place.footnote, "доставка своей карточки — словами")
    }

    /// Координаты округлены до метра, срок и конец проходят конверт, неверные поля — без карточки.
    func testLocationContent() throws {
        let point = ChatLocation(latitude: 52.516274999, longitude: 13.3777, accuracy: 12, at: moment)
        XCTAssertEqual(LocationContent(point).lat, 52.51627)
        XCTAssertNil(LocationContent(point).live)
        let ended = LocationContent(live.finished())
        XCTAssertNil(ended.lat)
        XCTAssertEqual(ended.model?.ended, true)
        XCTAssertNil(LocationContent.packed(live).lat, "живая точка в историю компьютера не переносится")
        func model(_ json: String) throws -> ChatLocation? {
            try JSONDecoder().decode(LocationContent.self, from: Data(json.utf8)).model
        }
        XCTAssertNil(try model(#"{"lat":91,"lon":0,"at":1797962700}"#))
        XCTAssertNil(try model(#"{"at":1797962700}"#))
        XCTAssertNil(try model(#"{"lat":1,"lon":1,"at":1797962700,"live":{"d":90000}}"#), "дольше восьми часов нельзя")
        XCTAssertNil(try model(#"{"lat":1,"lon":1,"acc":-5,"at":1797962700}"#)?.accuracy)
    }

    /// Старая точка новую не заменяет, срок не продлевается, конец окончателен.
    func testLiveUpdates() {
        let start = live
        let older = ChatLocation(latitude: 1, longitude: 1, at: moment.addingTimeInterval(-5), liveSeconds: 900)
        XCTAssertEqual(start.updated(by: older), start)
        let next = start.updated(by: ChatLocation(latitude: 53, longitude: 14, at: moment.addingTimeInterval(60), liveSeconds: 28_800))
        XCTAssertEqual(next.latitude, 53)
        XCTAssertEqual(next.until, start.until)
        XCTAssertEqual(next.liveSeconds, 900)
        let ended = next.updated(by: ChatLocation(at: moment, liveSeconds: 900, ended: true))
        XCTAssertFalse(ended.hasPoint)
        XCTAssertEqual(ended.updated(by: next), ended)
        XCTAssertTrue(start.isOverdue(moment.addingTimeInterval(900)))
    }

    /// Трансляция вышедшего из группы показана завершённой, разовая точка остаётся; на карте — только идущие.
    func testLeftMemberAndViewer() {
        let mine = message(place: live, member: "ANNA")
        func entries(_ members: Set<String>?) -> [ChatTimelineEntry] {
            ChatTimelineBuilder.entries(messages: [mine], calls: [], peerName: "Family", firstUnreadID: nil, isGroup: true, members: members)
        }
        XCTAssertEqual(ChatLocationViewer.shown("m", in: entries(["anna"])).count, 1)
        XCTAssertTrue(ChatLocationViewer.shown("m", in: entries([])).isEmpty)
        XCTAssertEqual(ChatLocationViewer.shown("m", in: entries(nil)).count, 1)
        let point = message(place: ChatLocation(latitude: 1, longitude: 1, at: moment))
        XCTAssertEqual(row(point, left: true).location?.hasPoint, true)
        XCTAssertEqual(row(mine).location?.isStale(moment.addingTimeInterval(601)), true)
    }

    /// Снимки карточек: светлая, тёмная и самый крупный шрифт.
    func testCardSnapshots() throws {
        let mark = ArrivalMark.at(.home, phrase: L10n.Chat.arrivalHome, date: moment)
        var own = message(outgoing: true, mark: mark)
        own.readAt = moment
        let rows = [row(own), row(message(mark: .at(.arrived, phrase: L10n.Chat.arrivalArrived, date: moment))), row(message(place: live)),
                    row(message(outgoing: true, place: live.finished()))]
        for (name, scheme, size) in [("light", ColorScheme.light, DynamicTypeSize.large), ("dark", .dark, .large),
                                     ("huge", .light, .accessibility5)] {
            let view = VStack(spacing: InlySpacing.m) {
                ForEach(rows.indices, id: \.self) { ChatMessageView(row: rows[$0]) { _ in } }
            }
            .padding()
            .frame(width: 390)
            .background(InlyColor.screenBackground)
            .environment(\.colorScheme, scheme)
            .environment(\.dynamicTypeSize, size)
            let renderer = ImageRenderer(content: view)
            renderer.scale = 2
            let image = try XCTUnwrap(renderer.uiImage)
            XCTAssertGreaterThan(image.size.height, 300)
            let shot = XCTAttachment(image: image)
            shot.name = "cards-\(name)"
            shot.lifetime = .keepAlways
            add(shot)
        }
    }
}
