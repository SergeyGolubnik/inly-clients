//
//  CalendarTests.swift
//  Inly · Тесты сообщений
//
//  Что делает: проверяет слияние правок календаря, местный день, 29 февраля, очередь, перенос истории и напоминания.
//  Зачем: правила должны совпадать с Kotlin (GroupCalendarTest), иначе у семьи будут разные календари.
//  Связи: GroupCalendar, EventDraft, ReminderPlan, CalendarNotifications, MessagesService, HistoryReader, ADR-103.
//

import UserNotifications
import XCTest
@testable import GlassesVoice

/// Календарь группы без сети и после синхронизации.
@MainActor
final class CalendarTests: XCTestCase {
    /// Тестовая группа.
    private let group = "11111111-1111-1111-1111-111111111111"
    /// Ключ её чата.
    private var chat: String { GroupChat.key(group) }
    /// Пояс без перевода часов.
    private let moscow = TimeZone(identifier: "Europe/Moscow")!
    /// Пояс с переводом часов.
    private let berlin = TimeZone(identifier: "Europe/Berlin")!
    /// 24 декабря 2026, 19:00 в Москве.
    private let evening = 1_798_128_000

    /// Локальная запись действия после доставки.
    private func row(_ change: CalendarChange, at: TimeInterval = 1) -> ChatMessage {
        var message = ChatMessage(id: UUID().uuidString, clientID: nil, contactID: chat, outgoing: false,
                                  createdAt: Date(timeIntervalSince1970: at))
        message.cal = change
        return message
    }

    /// Момент местного времени.
    private func moment(_ day: CalendarDay, _ hour: Int, _ zone: TimeZone) -> Date { day.date(hour: hour, zone: zone) }

    /// Перенос и новое название сохраняются оба при любом порядке, удаление окончательно.
    func testConcurrentEditsMergeAndRemovalWins() throws {
        let add = CalendarChange.add(" Ужин ", at: evening)
        let event = try XCTUnwrap(GroupCalendar.from([row(add)]).events.first)
        XCTAssertEqual(event.title, "Ужин")
        let rename = try XCTUnwrap(event.edit(title: "Ужин у мамы", at: evening, birthday: nil))
        let move = try XCTUnwrap(event.edit(title: "Ужин", at: evening + 3600, birthday: nil))
        XCTAssertNil(rename.at)
        XCTAssertNil(move.title)
        XCTAssertNil(event.edit(title: "Ужин ", at: evening, birthday: nil))
        let rows = [row(add), row(rename), row(move), row(move)]
        let merged = GroupCalendar.from(rows)
        XCTAssertEqual(merged, GroupCalendar.from(rows.reversed()))
        XCTAssertEqual(merged.events, [CalendarEvent(id: event.id, title: "Ужин у мамы", at: evening + 3600, rev: 2)])
        let late = try XCTUnwrap(CalendarEvent(id: event.id, title: "Ужин", at: evening, rev: 9).edit(title: "X", at: evening, birthday: nil))
        XCTAssertTrue(GroupCalendar.from(rows + [row(event.remove()), row(late)]).events.isEmpty)
        XCTAssertTrue(GroupCalendar.from([row(rename)]).events.isEmpty)
    }

    /// Момент общий, местный день свой, дата рождения одна. Сегодняшнее остаётся предстоящим.
    func testZonesUpcomingAndPast() {
        let auckland = TimeZone(identifier: "Pacific/Auckland")!
        let today = CalendarDay(year: 2026, month: 12, day: 24)
        let event = CalendarEvent(id: "e", title: "Звонок", at: evening, rev: 1)
        XCTAssertEqual(event.day(zone: moscow, today: today), today)
        XCTAssertEqual(event.day(zone: auckland, today: today), today.adding(1))
        let birthday = CalendarEvent(id: "b", title: "Аня", birthday: BirthDate(month: 12, day: 25), rev: 1)
        for zone in [moscow, auckland] { XCTAssertEqual(birthday.day(zone: zone, today: today), today.adding(1)) }
        let calendar = GroupCalendar.from([
            row(.add("Сегодня", at: evening)), row(.add("Вчера", at: evening - 86_400)),
            row(.add("Аня", birthday: BirthDate(month: 12, day: 24, year: 1986))), row(.add("Боря", birthday: BirthDate(month: 12, day: 23))),
        ])
        XCTAssertEqual(calendar.upcoming(zone: moscow, today: today).map(\.title), ["Аня", "Сегодня", "Боря"])
        XCTAssertEqual(calendar.past(zone: moscow, today: today).map(\.title), ["Вчера"])
    }

    /// 29 февраля в невисокосный год — 28 февраля.
    func testLeapDay() {
        let date = BirthDate(month: 2, day: 29, year: 2000)
        XCTAssertTrue(date.isValid && BirthDate(month: 2, day: 29).isValid)
        XCTAssertEqual(date.next(from: CalendarDay(year: 2027, month: 1, day: 1)), CalendarDay(year: 2027, month: 2, day: 28))
        XCTAssertEqual(date.next(from: CalendarDay(year: 2027, month: 3, day: 1)), CalendarDay(year: 2028, month: 2, day: 29))
        XCTAssertEqual(date.age(on: CalendarDay(year: 2027, month: 2, day: 28)), 27)
        XCTAssertNil(BirthDate(month: 2, day: 29).age(on: CalendarDay(year: 2027, month: 2, day: 28)))
        for bad in [BirthDate(month: 2, day: 29, year: 2001), BirthDate(month: 2, day: 30), BirthDate(month: 13, day: 1),
                    BirthDate(month: 1, day: 1, year: 1899)] { XCTAssertFalse(bad.isValid) }
        XCTAssertEqual(CalendarDay(year: 2026, month: 12, day: 31).adding(1), CalendarDay(year: 2027, month: 1, day: 1))
    }

    /// Единый формат из groups.md и границы контракта.
    func testFormatAndBounds() throws {
        let json = """
        {"g":"\(group)","svc":"calendar","cal":{"id":"73e06256-7eaa-494b-9a26-137a15cec480",
        "op":"63fc7fea-53be-4b13-90f4-4b870ba18cab","rev":1,"title":"Аня","bday":{"m":2,"d":29}}}
        """
        let change = try XCTUnwrap(JSONDecoder().decode(E2eContent.self, from: Data(json.utf8)).cal)
        XCTAssertEqual(change.birthday, BirthDate(month: 2, day: 29))
        let object = try XCTUnwrap(JSONSerialization.jsonObject(with: JSONEncoder().encode(change)) as? [String: Any])
        XCTAssertEqual(object["bday"] as? [String: Int], ["m": 2, "d": 29])
        XCTAssertEqual(Set(object.keys), ["id", "op", "rev", "title", "bday"])
        var both = change
        both.at = evening
        XCTAssertNil(both.normalized)
        for bad in [CalendarChange.add(" ", at: evening), .add("A"), .add("A", at: 0), .add("A", at: 4_102_444_800),
                    .add(String(repeating: "🍐", count: 61), at: evening)] { XCTAssertNil(bad.normalized) }
        XCTAssertNotNil(CalendarEvent(id: change.id, title: "A", at: evening, rev: 1).remove().normalized)
    }

    /// Новичку повторяем выигравшие операции предстоящих событий, и только один раз.
    func testMissingForNewMember() throws {
        let today = CalendarDay(year: 2026, month: 12, day: 20)
        let add = CalendarChange.add("A", at: evening)
        let rename = try XCTUnwrap(GroupCalendar.from([row(add)]).events.first?.edit(title: "B", at: evening, birthday: nil))
        let rows = [row(add, at: 10), row(rename, at: 20), row(.add("Прошло", at: evening - 864_000), at: 10)]
        func missing(_ rows: [ChatMessage], _ joined: Int) -> [CalendarChange] {
            GroupCalendar.missing(rows, joinedAt: joined, zone: moscow, today: today)
        }
        XCTAssertEqual(missing(rows, 30), [rename, add])
        XCTAssertEqual(missing(rows, 15), [add])
        XCTAssertTrue(missing(rows + [row(add, at: 40), row(rename, at: 41)], 30).isEmpty)
    }

    /// Форма не трогает неизменённые поля и повторяющийся осенью час.
    func testDraft() throws {
        var draft = EventDraft(now: Date(timeIntervalSince1970: TimeInterval(evening + 100)), zone: moscow)
        XCTAssertEqual(draft.start.timeIntervalSince1970, TimeInterval(evening + 3600))
        XCTAssertNil(draft.save())
        draft.title = " Ёлка "
        XCTAssertEqual(draft.save()?.change?.title, "Ёлка")
        draft.isBirthday = true
        XCTAssertNil(draft.save())
        draft.birthday = BirthDate(month: 2, day: 29)
        XCTAssertNil(try XCTUnwrap(draft.save()).event.at)
        let source = CalendarEvent(id: CalendarChange.newID(), title: "Смена", at: evening + 7, rev: 3)
        var edit = EventDraft(source, now: Date())
        XCTAssertNil(try XCTUnwrap(edit.save(current: source)).change)
        edit.title = "Ночь"
        var newer = source
        newer.rev = 7
        let change = try XCTUnwrap(edit.save(current: newer)?.change)
        XCTAssertNil(change.at)
        XCTAssertEqual(change.rev, 8)
    }

    /// Обрыв между сохранением и ответом: повтор с тем же client_id, затем перенос на новое устройство.
    func testRestartRetriesTheSameOperationAndTransfersHistory() async throws {
        let folder = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString)
        let url = folder.appendingPathComponent("history.json")
        defer { try? FileManager.default.removeItem(at: folder) }
        let original = MessagesStore(fileURL: url)
        let offline = FakeMessagesBackend()
        offline.sendFailure = .network("offline")
        let writer = MessagesService(backend: offline, store: original)
        defer { writer.cleaner.stop() }
        await writer.changeCalendar(.add("Ужин", at: evening), to: "personal")
        XCTAssertTrue(offline.sent.isEmpty)
        await writer.changeCalendar(.add("Ужин", at: evening), to: chat)
        let attempt = try XCTUnwrap(offline.sent.first)
        XCTAssertEqual(attempt.body["silent"] as? Bool, true)
        XCTAssertNil(attempt.body["text"])
        XCTAssertNil(attempt.body["cal"])
        XCTAssertEqual(GroupCalendar.from(original.messages(for: chat)).failedIDs, [attempt.clientID])
        original.update(id: attempt.clientID, contactID: chat) { $0.delivery = .sending; $0.failureCode = nil }
        original.flush()
        let reopened = MessagesStore(fileURL: url)
        let backend = FakeMessagesBackend()
        let service = MessagesService(backend: backend, store: reopened)
        defer { service.cleaner.stop() }
        XCTAssertNil(reopened.lastMessage(for: chat))
        await service.resendPending()
        XCTAssertEqual(backend.sent.first?.clientID, attempt.clientID)
        XCTAssertEqual(backend.sent.first?.cal, attempt.cal)
        let after = reopened.messages(for: chat)
        XCTAssertFalse(GroupCalendar.from(after).pending)
        let packet = folder.appendingPathComponent("package")
        try HistoryUploader.write(chats: [chat: after], files: nil, to: packet)
        var refs: [FileRef] = []
        let imported = HistoryReader.read(packet, files: nil, refs: &refs)
        XCTAssertEqual(GroupCalendar.from(imported[chat] ?? []), GroupCalendar.from(after))
        XCTAssertNil(HistoryReader.message(HistoryUploader.json(after[0]), contactID: "personal"))
        let event = try XCTUnwrap(GroupCalendar.from(after).events.first)
        await service.changeCalendar(event.remove(), to: chat)
        XCTAssertEqual(reopened.messages(for: chat).map { $0.cal?.removed }, [true])
    }

    /// События не вытесняются лентой и не считаются непрочитанными.
    func testSurvivesHistoryLimit() {
        let store = MessagesStore(fileURL: nil)
        store.insert(row(.add("Ужин", at: evening)))
        XCTAssertEqual(store.unreadCount(for: chat), 0)
        for index in 0...MessagesTuning.maxMessagesPerChat {
            store.insert(ChatMessage(id: "m\(index)", contactID: chat, outgoing: true, text: "hi", createdAt: Date()))
        }
        XCTAssertEqual(GroupCalendar.from(store.messages(for: chat)).events.count, 1)
        XCTAssertNil(store.message(id: "m0", contactID: chat))
    }

    /// Напоминания: местное время, только будущие, только действующие группы, не больше предела.
    func testReminderPlan() {
        let event = CalendarChange.add("Ужин", at: evening)
        let birthday = CalendarChange.add("Аня", birthday: BirthDate(month: 12, day: 25, year: 1986))
        let choices = [CalendarReminder.key(chat, event.id): CalendarReminder.hour, CalendarReminder.key(chat, birthday.id): .day]
        func plan(_ now: Int, _ zone: TimeZone, _ active: Set<String>) -> [ReminderPlan] {
            ReminderPlan.all(chats: [chat: [row(event), row(birthday)]], choices: choices, active: active,
                             now: Date(timeIntervalSince1970: TimeInterval(now)), zone: zone)
        }
        let eve = CalendarDay(year: 2026, month: 12, day: 24)
        let all = plan(evening - 86_400, moscow, [chat])
        XCTAssertEqual(all.map(\.fireAt), [moment(eve, 9, moscow), Date(timeIntervalSince1970: TimeInterval(evening - 3600)),
                                           moment(CalendarDay(year: 2027, month: 12, day: 24), 9, moscow)])
        XCTAssertEqual(plan(evening - 86_400, berlin, [chat]).first?.fireAt, moment(eve, 9, berlin))
        XCTAssertEqual(plan(evening, moscow, [chat]).map(\.day.year), [2027])
        XCTAssertTrue(plan(evening - 86_400, moscow, []).isEmpty)
    }

    /// Очередь iOS повторяет календарь: перенос заменяет уведомление, удаление и выход из группы убирают.
    func testNotificationsFollowCalendar() async throws {
        let suite = UUID().uuidString
        let defaults = try XCTUnwrap(UserDefaults(suiteName: suite))
        defer { defaults.removePersistentDomain(forName: suite) }
        var queue: [String: UNNotificationRequest] = ["message": UNNotificationRequest(identifier: "message", content: .init(), trigger: nil)]
        let notices = CalendarNotices(pending: { Array(queue.keys) }, remove: { $0.forEach { queue[$0] = nil } },
                                      add: { queue[$0.identifier] = $0 }, isAllowed: { true })
        let server = GroupSealedTests.Groups()
        server.view = GroupEntry(group: ChatGroup(id: group, title: "Семья", photoVersion: nil, myRole: .member, myMemberID: "a",
                                                  joinApproval: true, muted: false, memberCount: 1, createdAt: Date()), members: [])
        let groups = GroupsService(backend: server, engine: nil, fileURL: nil)
        try await groups.refresh()
        let messages = MessagesStore(fileURL: nil)
        let store = ReminderStore(defaults: defaults)
        let now = Date(timeIntervalSince1970: TimeInterval(evening - 864_000))
        let calendar = CalendarNotifications(store: store, messages: messages, groups: groups, notices: notices, now: { now })
        let add = CalendarChange.add("Ужин", at: evening)
        let birthday = CalendarChange.add("Аня", birthday: BirthDate(month: 12, day: 25, year: 1986))
        messages.insert(row(add))
        messages.insert(row(birthday))
        store.set(.hour, chat: chat, event: add.id)
        store.set(.start, chat: chat, event: birthday.id)
        XCTAssertEqual(ReminderStore(defaults: defaults).choices, store.choices)
        await calendar.refresh()
        let dinner = try XCTUnwrap(queue.values.first { $0.content.title == "Ужин" })
        let trigger = try XCTUnwrap(dinner.trigger as? UNCalendarNotificationTrigger)
        XCTAssertEqual(trigger.nextTriggerDate(), Date() > Date(timeIntervalSince1970: TimeInterval(evening - 3600))
            ? nil : Date(timeIntervalSince1970: TimeInterval(evening - 3600)))
        // Дата рождения не привязана к поясу.
        let party = try XCTUnwrap(queue.values.first { $0.content.title == L10n.Chat.calendarBirthdayOf("Аня") }?.trigger as? UNCalendarNotificationTrigger)
        XCTAssertNil(party.dateComponents.timeZone)
        XCTAssertEqual(party.dateComponents.hour, 9)
        // Касание открывает группу.
        let delegate = PushNotificationDelegate()
        var opened: String?
        delegate.onOpenChat = { opened = $0 }
        delegate.handleGroupTap(dinner.content.userInfo, action: UNNotificationDefaultActionIdentifier)
        XCTAssertEqual(opened, chat)
        // Перенос на другом телефоне.
        let event = try XCTUnwrap(GroupCalendar.from(messages.messages(for: chat)).events.first { $0.id == add.id })
        messages.insert(row(try XCTUnwrap(event.edit(title: "Обед", at: evening + 60, birthday: nil))))
        await calendar.refresh()
        XCTAssertEqual(queue[dinner.identifier]?.content.title, "Обед")
        messages.insert(row(event.remove()))
        await calendar.refresh()
        XCTAssertNil(queue[dinner.identifier])
        store.forget(chat: chat)
        await calendar.refresh()
        XCTAssertEqual(Array(queue.keys), ["message"])
    }

    /// Месяц в форме дня рождения подписан словом на языке телефона (ERR-0366).
    func testMonthNames() {
        XCTAssertEqual(CalendarText.months(Locale(identifier: "ru_RU")).last?.lowercased(), "декабрь")
        XCTAssertEqual(CalendarText.months(Locale(identifier: "de_DE"))[1], "Februar")
        XCTAssertEqual(CalendarText.months(Locale(identifier: "en_US")).first, "January")
    }
}
