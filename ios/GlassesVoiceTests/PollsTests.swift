//
//  PollsTests.swift
//  Inly · Тесты сообщений
//
//  Что делает: опросы в группах (C-0070, ADR-077) — голоса мимо ленты, итог по последнему голосу, чистка номеров,
//  закрыть может только автор, после закрытия голоса не принимаются, голос раньше опроса ждёт его, отзыв; своя
//  отправка опроса и голоса (silent, итог по времени сервера); опрос в пакете истории.
//  Зачем: неверный итог опроса виден всей группе; голос строкой в ленте — шум.
//  Связи: ChatPoll, MessagesStore.applyPolls, MessagesService+Actions; Android — PollsTest.kt.
//

import XCTest
@testable import GlassesVoice

/// Тесты опросов.
@MainActor
final class PollsTests: XCTestCase {
    /// Группа.
    private let group = "6a1c2a0e-7c1b-4b8e-9d55-1d2f3a4b5c6d"
    /// «Сейчас» сервиса.
    private let now = Date(timeIntervalSince1970: 1_760_600_000)
    /// Опрос из примеров.
    private let poll = ChatPoll(question: "Куда?", options: ["Море", "Горы", "Дача"])

    /// Чат группы.
    private var chat: String { GroupChat.key(group) }

    /// Запись ленты группы от участника `member`.
    private func groupItem(_ id: String, seq: Int, member: String, created: Int? = nil) -> MessageFeedItem {
        MessageFeedItem(json: ["id": id, "seq": seq, "group_id": group, "sender_member_id": member, "direction": "in",
                               "created_at": created ?? seq, "text": "📊 Куда?"])!
    }

    /// Голос участника `member`.
    private func vote(_ id: String, seq: Int, member: String, _ choices: [Int], created: Int? = nil) -> MessageFeedItem {
        var item = groupItem(id, seq: seq, member: member, created: created)
        item.text = nil
        item.skipped = true
        let at = Date(timeIntervalSince1970: TimeInterval(created ?? seq))
        item.pollAction = PollAction(pollID: "p1", memberID: member, ballot: PollBallot(choices: choices, at: at, seq: seq))
        return item
    }

    /// Закрытие опроса участником `member`.
    private func close(_ id: String, seq: Int, member: String) -> MessageFeedItem {
        var item = groupItem(id, seq: seq, member: member)
        item.text = nil
        item.skipped = true
        item.pollAction = PollAction(pollID: "p1", memberID: member, ballot: nil)
        return item
    }

    /// Голоса мимо ленты; итог — последний голос; закрыть может только автор; после закрытия голоса не принимаются.
    func testVotesTallyAndClose() throws {
        let store = MessagesStore(fileURL: nil)
        var first = groupItem("p1", seq: 1, member: "anya")
        first.poll = poll
        var copies: [ChatMessage] = []
        var dropped: [String] = []
        let items = [first, vote("v1", seq: 2, member: "borya", [1]), vote("v2", seq: 3, member: "vera", [0, 1, 9]),
                     vote("v3", seq: 4, member: "borya", [2]), vote("v4", seq: 5, member: "borya", [0], created: 1),
                     close("c1", seq: 6, member: "borya")]
        _ = store.apply(items, next: 6, copies: &copies, now: nil, dropped: &dropped)
        XCTAssertEqual(store.messages(for: chat).map(\.id), ["p1"])
        XCTAssertEqual(Set(dropped), ["v1", "v2", "v3", "v4", "c1"])
        let result = try XCTUnwrap(store.message(id: "p1", contactID: chat)?.poll)
        XCTAssertEqual(result.choices(of: "borya"), [2])
        XCTAssertEqual(result.choices(of: "vera"), [0], "одиночный — один вариант, лишние номера мимо")
        XCTAssertEqual(result.counts, [1, 0, 1])
        XCTAssertFalse(result.closed, "чужое закрытие не действует")

        _ = store.apply([close("c2", seq: 7, member: "anya"), vote("v5", seq: 8, member: "vera", [2])], next: 8, copies: &copies,
                    now: nil, dropped: &dropped)
        let closed = try XCTUnwrap(store.message(id: "p1", contactID: chat)?.poll)
        XCTAssertTrue(closed.closed)
        XCTAssertEqual(closed.choices(of: "vera"), [0], "после закрытия голос не принимается")
    }

    /// Голос раньше опроса ждёт его; отзыв убирает из итога.
    func testEarlyVoteAndRetract() throws {
        let store = MessagesStore(fileURL: nil)
        store.apply([vote("v1", seq: 1, member: "borya", [1])], next: 1)
        XCTAssertTrue(store.messages(for: chat).isEmpty)
        var first = groupItem("p1", seq: 2, member: "anya", created: 0)
        first.poll = poll
        store.apply([first], next: 2)
        XCTAssertEqual(store.message(id: "p1", contactID: chat)?.poll?.choices(of: "borya"), [1])
        store.apply([vote("v2", seq: 3, member: "borya", [])], next: 3)
        let result = try XCTUnwrap(store.message(id: "p1", contactID: chat)?.poll)
        XCTAssertEqual(result.voters, 0)
        XCTAssertEqual(result.counts, [0, 0, 0])
    }

    /// Свой опрос и голос: silent, итог по времени сервера, кривой и личный не уходят; опрос — в пакете истории.
    func testSendPollVoteClose() async throws {
        let backend = FakeMessagesBackend()
        let store = MessagesStore(fileURL: nil)
        let service = MessagesService(backend: backend, store: store, now: { self.now })
        defer { service.cleaner.stop() }
        await service.sendPoll(question: "Куда?", options: ["Один"], multi: false, anon: false, to: chat)
        await service.sendPoll(question: "Куда?", options: ["А", "Б"], multi: false, anon: false, to: "c-личный")
        XCTAssertTrue(backend.sent.isEmpty)

        let failure = await service.sendPoll(question: " Куда? ", options: ["Море", " ", "Горы"], multi: true, anon: true, to: chat)
        XCTAssertNil(failure)
        XCTAssertEqual(backend.sent.last?.text, "📊 Куда?")
        XCTAssertEqual(backend.sent.last?.poll?.options, ["Море", "Горы"])
        XCTAssertNil(backend.sent.last?.body["silent"])
        let mine = try XCTUnwrap(store.messages(for: chat).last)
        XCTAssertEqual(mine.poll?.anon, true)

        await service.vote(contactID: chat, pollID: mine.id, choices: [1, 0, 7], myMemberID: "me")
        XCTAssertEqual(backend.sent.last?.body["silent"] as? Bool, true)
        XCTAssertEqual(backend.sent.last?.choices, [0, 1])
        XCTAssertEqual(store.messages(for: chat).count, 1, "голос строки не даёт")
        XCTAssertEqual(store.message(id: mine.id, contactID: chat)?.poll?.choices(of: "me"), [0, 1])

        await service.closePoll(contactID: chat, pollID: mine.id, myMemberID: "me")
        XCTAssertNil(backend.sent.last?.choices)
        XCTAssertEqual(store.message(id: mine.id, contactID: chat)?.poll?.closed, true)
        let count = backend.sent.count
        await service.vote(contactID: chat, pollID: mine.id, choices: [0], myMemberID: "me")
        XCTAssertEqual(backend.sent.count, count, "закрытый — голос не уходит")

        // Хранилище (JSON) не теряет опрос с голосами.
        let saved = try XCTUnwrap(store.message(id: mine.id, contactID: chat))
        let decoded = try JSONDecoder().decode(ChatMessage.self, from: JSONEncoder().encode(saved))
        XCTAssertEqual(decoded.poll, saved.poll)
    }
}
