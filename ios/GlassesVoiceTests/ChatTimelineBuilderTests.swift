//
//  ChatTimelineBuilderTests.swift
//  Inly · Тесты экрана контакта
//
//  Что делает: лента чата — сообщения и звонки по времени, разделитель перед каждым днём, «Новые сообщения» перед
//  первым непрочитанным; строка сообщения — галочки, «изменено», цитата ответа, что можно сделать; куда открыть ленту
//  (ERR-0226).
//  Зачем: 2.0-B, Ф9 — лента «как в WhatsApp» (владелец 12.10).
//  Связи: ChatTimelineBuilder, ChatMessageRow, ChatTimelineEntry, ChatMessage.
//

import XCTest
@testable import GlassesVoice

/// Тесты ленты чата.
@MainActor
final class ChatTimelineBuilderTests: XCTestCase {
    /// Календарь UTC (дни не зависят от пояса симулятора).
    private var calendar: Calendar {
        var calendar = Calendar(identifier: .gregorian)
        calendar.timeZone = TimeZone(identifier: "UTC")!
        return calendar
    }

    /// Сообщение для ленты.
    private func message(_ id: String, at seconds: TimeInterval, outgoing: Bool = false, read: Bool = true) -> ChatMessage {
        ChatMessage(id: id, contactID: "c1", outgoing: outgoing, text: id, createdAt: Date(timeIntervalSince1970: seconds),
                    readAt: read ? Date(timeIntervalSince1970: seconds) : nil)
    }

    /// Два дня, звонок между сообщениями, «Новые сообщения» перед первым непрочитанным.
    func testDaysCallsAndNewMessages() {
        let day1 = 1_760_500_000.0
        let day2 = day1 + 86_400
        let now = Date(timeIntervalSince1970: day2 + 60)
        let entries = ChatTimelineBuilder.entries(
            messages: [message("a", at: day1), message("b", at: day2, read: false)],
            calls: [RecentCall(id: "call", outgoing: true, viaLink: false, contactID: "c1", createdAt: Date(timeIntervalSince1970: day1 + 60))],
            peerName: "Anna", firstUnreadID: "b", now: now, calendar: calendar)
        XCTAssertEqual(entries.map(\.id).filter { !$0.hasPrefix("day-") }, ["message-a", "call-call", "new-messages", "message-b"])
        XCTAssertEqual(entries.filter { if case .day = $0 { return true } else { return false } }.count, 2, "one separator per day")
        guard case .day(_, let title) = entries.dropFirst(3).first(where: { if case .day = $0 { return true } else { return false } }) else {
            return XCTFail("second day separator")
        }
        XCTAssertEqual(title, L10n.Chat.dayToday)
    }

    /// Хвостик — у первого пузыря подряд с одной стороны; разделитель дня начинает группу заново (16.10).
    func testTailsOnFirstBubbleOfRun() {
        let day1 = 1_760_500_000.0
        let day2 = day1 + 86_400
        let entries = ChatTimelineBuilder.entries(
            messages: [message("a", at: day1), message("b", at: day1 + 10), message("c", at: day1 + 20, outgoing: true),
                       message("d", at: day1 + 30, outgoing: true), message("e", at: day2, outgoing: true)],
            calls: [], peerName: "Anna", firstUnreadID: nil, now: Date(timeIntervalSince1970: day2 + 60), calendar: calendar)
        // Хвостики сообщений по порядку.
        let tails = entries.compactMap { entry -> Bool? in if case .message(let row) = entry { return row.showsTail } else { return nil } }
        XCTAssertEqual(tails, [true, false, true, false, true])
    }

    /// Открытие чата (ERR-0226): есть непрочитанные — к «Новые сообщения» у верха, иначе к последней строке у низа.
    func testOpeningScrollTarget() {
        let day = 1_760_500_000.0
        let now = Date(timeIntervalSince1970: day + 600)
        let unread = ChatTimelineBuilder.entries(messages: [message("a", at: day), message("b", at: day + 60, read: false)], calls: [],
                                                 peerName: "Anna", firstUnreadID: "b", now: now, calendar: calendar)
        XCTAssertEqual(ChatTimelineEntry.openingTarget(in: unread), ChatTimelineEntry.ScrollTarget(id: "new-messages", atTop: true))
        let read = ChatTimelineBuilder.entries(
            messages: [message("a", at: day)],
            calls: [RecentCall(id: "call", outgoing: true, viaLink: true, contactID: "c1", createdAt: Date(timeIntervalSince1970: day + 120))],
            peerName: "Anna", firstUnreadID: nil, now: now, calendar: calendar)
        XCTAssertEqual(ChatTimelineEntry.openingTarget(in: read), ChatTimelineEntry.ScrollTarget(id: "call-call", atTop: false))
        XCTAssertNil(ChatTimelineEntry.openingTarget(in: []))
    }

    /// Своё: галочки по состоянию; «не отправлено» — подпись и повтор; изменённое — «изменено».
    func testOwnMessageStatus() {
        var own = message("o", at: 1_760_500_000, outgoing: true)
        own.readAt = nil
        XCTAssertEqual(ChatMessageRow(message: own, peerName: "Anna", replied: nil).statusSymbol, InlySymbol.messageSent)
        own.deliveredAt = Date()
        XCTAssertEqual(ChatMessageRow(message: own, peerName: "Anna", replied: nil).statusSymbol, InlySymbol.messageDelivered)
        own.readAt = Date()
        let read = ChatMessageRow(message: own, peerName: "Anna", replied: nil)
        XCTAssertEqual(read.statusSymbol, InlySymbol.messageRead)
        XCTAssertTrue(read.statusHighlighted)
        XCTAssertTrue(read.canEdit && read.canDeleteForEveryone)
        own.delivery = .failed
        own.failureCode = "network"
        let failed = ChatMessageRow(message: own, peerName: "Anna", replied: nil)
        XCTAssertEqual(failed.footnote, L10n.Chat.failureRetry)
        XCTAssertTrue(failed.canRetry)
        XCTAssertFalse(failed.canEdit, "an unsent message cannot be edited on the server")
        own.failureCode = "peer_blocked"
        XCTAssertFalse(ChatMessageRow(message: own, peerName: "Anna", replied: nil).canRetry, "a block is not retried")
        var edited = message("e", at: 1_760_500_000, outgoing: true)
        edited.editedAt = Date()
        let time = edited.createdAt.formatted(date: .omitted, time: .shortened)
        XCTAssertEqual(ChatMessageRow(message: edited, peerName: "Anna", replied: nil).meta, L10n.Chat.messageMetaEdited(time))
    }

    /// У быстрой фразы видны очередь и квитанции. Отметки группы не означают, что прочитали все.
    func testArrivalStatusTextAndRetry() {
        var own = message("quick", at: 1_760_500_000, outgoing: true, read: false)
        func row(group: Bool = false) -> ChatMessageRow {
            ChatMessageRow(message: own, peerName: "Anna", replied: nil, isGroup: group)
        }
        XCTAssertNil(row().footnote)
        own.arrival = true
        own.delivery = .sending
        XCTAssertEqual(row().footnote, L10n.Chat.statusSending)
        own.delivery = .failed
        own.failureCode = "network"
        XCTAssertTrue(row().canRetry)
        XCTAssertFalse(row().footnoteIsError)
        XCTAssertEqual(row().footnote, L10n.Chat.arrivalWaiting)
        XCTAssertEqual(row().statusSymbol, InlySymbol.messageSending)
        own.failureCode = "unavailable"
        XCTAssertTrue(row().canRetry)
        XCTAssertTrue(row().footnoteIsError)
        XCTAssertEqual(row().footnote, L10n.Chat.failureRetry)
        own.failureCode = nil
        own.delivery = .sent
        XCTAssertEqual(row().footnote, L10n.Chat.statusSent)
        own.readAt = Date()
        XCTAssertEqual(row(group: true).footnote, L10n.Chat.arrivalReadGroup)
        own.readAt = nil
        own.deliveredAt = Date()
        XCTAssertEqual(row().footnote, L10n.Chat.statusDelivered)
        own.readAt = Date()
        XCTAssertEqual(row().footnote, L10n.Chat.statusRead)
        own.deleted = true
        XCTAssertNil(row().footnote)
    }

    /// Чужое сообщение: текст в пузыре; цитата ответа — имя собеседника или «Вы».
    func testMessageAndQuote() {
        let incoming = message("Hola", at: 1_760_500_000)
        let shown = ChatMessageRow(message: incoming, peerName: "Anna", replied: nil)
        XCTAssertEqual(shown.text, "Hola", "в пузыре то, что отдал сервер")
        XCTAssertNil(shown.footnote)
        let reply = ChatMessageRow(message: message("r", at: 1_760_500_100, outgoing: true), peerName: "Anna", replied: incoming)
        XCTAssertEqual(reply.quoteTitle, "Anna")
        XCTAssertEqual(reply.quoteText, "Hola")
        XCTAssertEqual(ChatMessageRow(message: message("Bonjour", at: 1), peerName: "Anna", replied: nil).text, "Bonjour")
    }

    /// Строка таймера исчезающих (C-0068): не пузырь, а сервисная строка по центру; своё — «Ты включил(а)…»,
    /// чужое — по имени собеседника; выключенный таймер — «Имя выключил(а)…».
    func testDisappearingServiceLine() {
        let day = 1_760_500_000.0
        let now = Date(timeIntervalSince1970: day + 600)
        // Чужое включение таймера на 1 день.
        var peerOn = message("svc-peer", at: day + 30)
        peerOn.disappearSet = DisappearTimer.day
        // Своё выключение.
        var mineOff = message("svc-mine", at: day + 60, outgoing: true)
        mineOff.disappearSet = 0
        let entries = ChatTimelineBuilder.entries(messages: [message("a", at: day), peerOn, mineOff], calls: [],
                                                  peerName: "Anna", firstUnreadID: nil, now: now, calendar: calendar)
        let lines = entries.compactMap { entry -> String? in if case .service(_, let text) = entry { return text } else { return nil } }
        XCTAssertEqual(lines, [L10n.Chat.disappearOnPeer("Anna", L10n.Chat.disappearDay), L10n.Chat.disappearOffYou])
        // Id строки — со своей приставкой (не пузырь).
        XCTAssertEqual(entries.last?.id, "service-svc-mine")
    }

    /// Ответ на исчезнувшее сообщение: цитата без имени автора, «Сообщение исчезло», касание ничего не делает (C-0068).
    func testReplyToVanishedMessage() {
        var reply = message("reply", at: 1_760_500_100)
        reply.replyTo = "gone"
        let row = ChatMessageRow(message: reply, peerName: "Anna", replied: nil)
        XCTAssertEqual(row.quoteText, L10n.Chat.messageVanished)
        XCTAssertNil(row.quoteTitle)
        XCTAssertNil(row.replyToID)
    }

    /// Исчезающее сообщение: у времени пузыря — значок таймера (C-0068).
    func testDisappearingFlag() {
        var fading = message("dt", at: 1_760_500_000)
        fading.disappearS = 86_400
        XCTAssertTrue(ChatMessageRow(message: fading, peerName: "Anna", replied: nil).disappearing)
        XCTAssertFalse(ChatMessageRow(message: message("plain", at: 1_760_500_000), peerName: "Anna", replied: nil).disappearing)
    }

    /// Направление письма строки — по самому тексту (ar/he справа налево), языка сообщения сервер не отдаёт (ADR-025).
    func testRightToLeftComesFromText() {
        XCTAssertTrue(ChatMessageRow(message: message("مرحبا", at: 1), peerName: "Anna", replied: nil).rightToLeft)
        XCTAssertTrue(ChatMessageRow(message: message("שלום", at: 1), peerName: "Anna", replied: nil).rightToLeft)
        XCTAssertFalse(ChatMessageRow(message: message("Hello", at: 1), peerName: "Anna", replied: nil).rightToLeft)
        // Удалённое у всех — текста нет, письмо не определяется: слева направо.
        var deleted = message("مرحبا", at: 1)
        deleted.deleted = true
        XCTAssertFalse(ChatMessageRow(message: deleted, peerName: "Anna", replied: nil).rightToLeft)
    }

    /// Поиск по чату (Ф9c): запрос в тексте, без учёта регистра и пробелов по краям; удалённые не ищутся.
    func testSearchMatching() {
        let hola = message("hola", at: 10)
        var gone = message("hello-gone", at: 20)
        gone.deleted = true
        let hello = message("Hello there", at: 15)
        let all = [message("other", at: 1), hola, hello, gone]
        // Ищется сам текст сообщения: «hola» не считается, даже если в другом сообщении есть «Hello there».
        XCTAssertEqual(ChatTimelineBuilder.matching(all, query: " HELLO ").map(\.id), ["Hello there"])
        XCTAssertEqual(ChatTimelineBuilder.matching(all, query: "oth").map(\.id), ["other"])
        XCTAssertTrue(ChatTimelineBuilder.matching(all, query: "  ").isEmpty)
    }
}
