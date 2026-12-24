//
//  SosServiceTests.swift
//  Inly · Тесты
//
//  Что делает: проверяет SOS: отсчёт и отмену, получателей, точку следом, отсутствие сети, отбой, перезапуск, карточку.
//  Зачем: случайный или устаревший SOS пугает близких, а потерянный опасен (C-0117, ADR-108).
//  Связи: SosService, SosMark, ChatSosUi, OutgoingMessage, MessageNotifications.
//

import SwiftUI
import XCTest
@testable import GlassesVoice

/// Правила SOS.
@MainActor
final class SosServiceTests: XCTestCase {
    /// Управляемый источник точек.
    private final class Source: LocationSource {
        /// Разрешение.
        var allowed = LocationAccess.precise
        /// Куда отдавать точки.
        var feed: AsyncStream<LocationFix>.Continuation?
        /// Разрешение сейчас.
        func access() -> LocationAccess { allowed }
        /// Включена.
        func isEnabled() async -> Bool { true }
        /// Запрос.
        func request() async -> LocationAccess { allowed }
        /// Точки даёт тест.
        func fixes(background: Bool) -> AsyncStream<LocationFix> { AsyncStream { feed = $0 } }
    }

    /// Сервер.
    private let backend = FakeMessagesBackend()
    /// История в памяти.
    private let store = MessagesStore(fileURL: nil)
    /// Источник.
    private let source = Source()
    /// Настройки теста.
    private let suite = "sos.\(UUID().uuidString)"
    /// Кому можно писать.
    private var allowed: Set<String> = ["anna", "mike"]
    /// Отсчёт стоит, пока тест не отпустит.
    private var ticks = 0
    /// Сервис сообщений.
    private var messages: MessagesService!
    /// Трансляции.
    private var live: LiveLocationController!
    /// SOS.
    private var sos: SosService!

    /// Новый сервис.
    override func setUp() async throws {
        messages = MessagesService(backend: backend, store: store)
        live = LiveLocationController(messages: messages, source: source, journal: LiveJournal(url: nil),
                                      audience: LiveAudience(allows: { _ in true }, members: { _ in nil }), runsLoops: false)
        sos = service()
    }

    /// Убирает настройки и таймеры.
    override func tearDown() async throws {
        messages.cleaner.stop()
        UserDefaults().removePersistentDomain(forName: suite)
    }

    /// Сервис над теми же данными — как после перезапуска.
    private func service() -> SosService {
        SosService(messages: messages, live: live, source: source, defaults: UserDefaults(suiteName: suite)!,
                   allows: { [unowned self] in allowed.contains($0) }, search: .milliseconds(300), pause: { [unowned self] _ in
                       while ticks == 0 {
                           try Task.checkCancellation()
                           try await Task.sleep(for: .milliseconds(2))
                       }
                       ticks -= 1
                   })
    }

    /// Ждёт условия до двух секунд.
    private func wait(_ what: String, line: UInt = #line, _ ready: () -> Bool) async {
        for _ in 0..<400 where !ready() { try? await Task.sleep(for: .milliseconds(5)) }
        XCTAssertTrue(ready(), what, line: line)
    }

    /// Полный отсчёт.
    private func fire(line: UInt = #line) async {
        ticks = SosService.countdown
        sos.arm(seconds: SosService.countdown)
        await wait("SOS ушёл", line: line) { sos.saved.alert != nil && sos.rows.allSatisfy { $0.status != .sending } }
    }

    /// До конца отсчёта в очереди пусто; отмена не оставляет следов.
    func testCancelLeavesNothing() async {
        sos.choose("anna", true)
        ticks = 4
        sos.arm(seconds: 5)
        await wait("последняя секунда") { sos.secondsLeft == 1 }
        XCTAssertTrue(store.messages(for: "anna").isEmpty)
        sos.disarm()
        ticks = 5
        try? await Task.sleep(for: .milliseconds(50))
        XCTAssertNil(sos.secondsLeft)
        XCTAssertNil(sos.saved.alert)
        XCTAssertTrue(backend.sent.isEmpty && store.messages(for: "anna").isEmpty)
    }

    /// Каждому своё сообщение с одним номером; второй SOS поверх идущего не начинается; лишние люди не выбираются.
    func testEveryoneGetsOwnMessage() async {
        sos.choose("anna", true)
        sos.choose("mike", true)
        await fire()
        sos.arm(seconds: 5)
        XCTAssertNil(sos.secondsLeft)
        XCTAssertEqual(Set(backend.sent.map(\.contactID)), ["anna", "mike"])
        XCTAssertEqual(backend.sent.count, 2)
        XCTAssertEqual(Set(backend.sent.compactMap(\.sos?.id)).count, 1)
        XCTAssertTrue(backend.sent.allSatisfy { $0.sos?.kind == .on })
        XCTAssertEqual(sos.rows.map(\.status), [.sent, .sent])
        allowed = Set((1...12).map { "p\($0)" })
        for n in 1...12 { sos.choose("p\(n)", true) }
        XCTAssertEqual(sos.people, (1...10).map { "p\($0)" })
        allowed = ["p2"]
        XCTAssertEqual(sos.people, ["p2"], "заблокированный и удалённый пропускаются")
    }

    /// SOS уходит сразу, точка — отдельным сообщением; нет точки или разрешения — SOS без неё.
    func testPlaceFollows() async {
        sos.choose("anna", true)
        sos.setWithPlace(true)
        await fire()
        XCTAssertEqual(backend.sent.count, 1)
        await wait("ищем") { source.feed != nil && sos.place == .searching }
        source.feed?.yield(LocationFix(latitude: 52.5, longitude: 13.4, accuracy: 10, at: Date()))
        await wait("точка ушла") { backend.sent.count == 2 }
        XCTAssertEqual(backend.sent.last?.location?.latitude, 52.5)
        XCTAssertNil(backend.sent.last?.sos)
        XCTAssertEqual(sos.place, .added)
        sos.standDown()
        await wait("отбой") { sos.rows.allSatisfy { $0.status == .sent } }
        sos.finish()
        await fire()
        await wait("не нашли") { sos.place == .missing }
        sos.standDown()
        sos.finish()
        source.allowed = .none
        await fire()
        await wait("нельзя") { sos.place == .missing }
        XCTAssertEqual(backend.sent.filter { $0.location != nil }.count, 1)
    }

    /// Отбой раньше точки её отменяет.
    func testStandDownBeforePlace() async {
        sos.choose("anna", true)
        sos.setWithPlace(true)
        await fire()
        await wait("ищем") { source.feed != nil }
        sos.standDown()
        source.feed?.yield(LocationFix(latitude: 52.5, longitude: 13.4, accuracy: 10, at: Date()))
        await wait("остановлено") { sos.place == .none }
        XCTAssertTrue(backend.sent.allSatisfy { $0.location == nil })
    }

    /// Нет сети: статус честный; после отбоя неотправленный SOS исчезает, уходит только отбой.
    func testOffline() async {
        sos.choose("anna", true)
        backend.sendFailure = .network("offline")
        await fire()
        XCTAssertEqual(sos.rows.map(\.status), [.waiting])
        XCTAssertEqual(SosTitle.text(sos.rows.map(\.status), ended: false), L10n.Sos.stateOffline)
        sos.standDown()
        await wait("остался только отбой") {
            let rows = store.messages(for: "anna")
            return rows.count == 1 && rows[0].sos?.kind == .off && rows[0].delivery == .failed
        }
        backend.sendFailure = nil
        await messages.resendPending()
        XCTAssertEqual(backend.sent.last?.sos?.kind, .off)
        XCTAssertEqual(sos.rows.map(\.status), [.sent])
        sos.finish()
        XCTAssertNil(sos.saved.alert)
    }

    /// Трансляция начинается каждому после SOS вместо точки и кончается с отбоем, даже после перезапуска.
    func testLiveFollowsAndStops() async throws {
        sos.choose("anna", true)
        sos.choose("mike", true)
        sos.setLive(true)
        await fire()
        XCTAssertTrue(live.shares.isEmpty)
        await wait("поиск точки") { source.feed != nil }
        source.feed?.yield(LocationFix(latitude: 55, longitude: 37, accuracy: 10, at: Date()))
        await wait("трансляции") { live.running.count == 2 }
        XCTAssertEqual(sos.place, .live)
        XCTAssertEqual(Set(live.running.map(\.seconds)), [SosService.liveSeconds])
        await wait("id сохранены") { sos.saved.alert?.places.count == 2 }
        sos = service()
        sos.standDown()
        XCTAssertTrue(live.running.isEmpty)
    }

    /// Отбой раньше первой точки: трансляция не начинается.
    func testStandDownBeforeLive() async {
        sos.choose("anna", true)
        sos.setLive(true)
        await fire()
        await wait("поиск точки") { source.feed != nil }
        sos.standDown()
        source.feed?.yield(LocationFix(latitude: 55, longitude: 37, accuracy: 10, at: Date()))
        await wait("поиск закончен") { sos.place == .none }
        XCTAssertTrue(live.shares.isEmpty)
    }

    /// Кнопку убирают в Настройках: люди остаются, идущий SOS виден до отбоя, после него кнопка снова скрыта.
    func testHiddenButton() async {
        sos.choose("anna", true)
        XCTAssertTrue(sos.isReady)
        sos.setButton(false)
        XCTAssertFalse(sos.isReady)
        sos = service()
        XCTAssertFalse(sos.isReady)
        XCTAssertEqual(sos.people, ["anna"])
        await fire()
        XCTAssertTrue(sos.isReady)
        sos.standDown()
        XCTAssertFalse(sos.isReady)
        sos.setButton(true)
        XCTAssertTrue(sos.isReady)
    }

    /// Запись прежней версии читается: выбранные люди не пропадают, кнопка видна.
    func testOldRecordKeepsPeople() {
        UserDefaults(suiteName: suite)!.set(Data(#"{"people":["anna"],"place":true}"#.utf8), forKey: StorageKeys.Defaults.sos)
        sos = service()
        XCTAssertEqual(sos.people, ["anna"])
        XCTAssertTrue(sos.saved.place && sos.showsButton && sos.isReady)
    }

    /// Повтор — тем же сообщением; после перезапуска отбой находит всех и тот же номер.
    func testRetryAndRestart() async {
        sos.choose("anna", true)
        sos.choose("mike", true)
        backend.sendFailure = .network("offline")
        await fire()
        backend.sendFailure = nil
        sos.retry()
        await wait("повтор") { sos.rows.allSatisfy { $0.status == .sent } }
        XCTAssertEqual(store.messages(for: "anna").count, 1)
        let number = sos.saved.alert?.id
        sos = service()
        XCTAssertTrue(sos.isActive)
        sos.standDown()
        await wait("отбой") { backend.sent.filter { $0.sos?.kind == .off }.count == 2 }
        XCTAssertEqual(Set(backend.sent.filter { $0.sos?.kind == .off }.map { $0.sos?.id }), [number])
    }

    /// Серверу открыт только вид и только рядом с конвертами; содержимое и пакет истории читаются обратно.
    func testWireShowsOnlyKind() throws {
        let mark = SosMark.at(.on, id: UUID().uuidString, date: Date())
        var out = OutgoingMessage(clientID: "k", contactID: "c", text: "FALLBACK")
        out.sos = mark
        XCTAssertNil(out.body["sos"])
        XCTAssertNil(out.body["text"])
        out.envelopes = []
        XCTAssertEqual(out.body["sos"] as? String, "on")
        XCTAssertEqual(SosContent(mark).model, mark)
        func content(_ json: String) throws -> SosMark? { try JSONDecoder().decode(SosContent.self, from: Data(json.utf8)).model }
        XCTAssertNil(try content(#"{"k":"later","i":"11111111-2222-4333-8444-555555555555","t":"2026-12-23T18:05:00Z"}"#))
        XCTAssertNil(try content(#"{"k":"on","i":"1","t":"2026-12-23T18:05:00Z"}"#))
        let full = try JSONEncoder().encode(E2eContent(text: "SOS", sos: SosContent(mark)))
        XCTAssertEqual(try JSONDecoder().decode(E2eContent.self, from: full).sos?.model, mark)
    }

    /// Карточка: отбой той же стороны показывает SOS отменённым; править и пересылать нельзя; снимки.
    func testCard() throws {
        let id = UUID().uuidString.lowercased()
        func message(_ kind: SosMark.Kind, outgoing: Bool = false) -> ChatMessage {
            ChatMessage(id: "\(kind)\(outgoing)", contactID: "a", outgoing: outgoing, text: "SOS", createdAt: Date(),
                        sos: .at(kind, id: id, date: Date()))
        }
        func rows(_ list: [ChatMessage]) -> [ChatMessageRow] {
            ChatTimelineBuilder.entries(messages: list, calls: [], peerName: "Anna", firstUnreadID: nil).compactMap {
                if case .message(let row) = $0 { return row }
                return nil
            }
        }
        XCTAssertEqual(rows([message(.on), message(.off, outgoing: true)]).first?.sos?.ended, false)
        let ended = rows([message(.on), message(.off)])
        XCTAssertEqual(ended.first?.sos?.ended, true)
        let own = rows([message(.on, outgoing: true)])
        XCTAssertFalse(own[0].canEdit || own[0].canForward)
        XCTAssertTrue(own[0].text.isEmpty)
        XCTAssertNotNil(own[0].footnote)
        for (name, scheme, size) in [("light", ColorScheme.light, DynamicTypeSize.large), ("dark", .dark, .large),
                                     ("huge", .light, .accessibility5)] {
            let list = ended + own
            let view = VStack(spacing: InlySpacing.m) {
                ForEach(list.indices, id: \.self) { ChatMessageView(row: list[$0]) { _ in } }
            }
            .padding().frame(width: 390).background(InlyColor.screenBackground)
            .environment(\.colorScheme, scheme).environment(\.dynamicTypeSize, size)
            let renderer = ImageRenderer(content: view)
            renderer.scale = 2
            let shot = XCTAttachment(image: try XCTUnwrap(renderer.uiImage))
            shot.name = "sos-\(name)"
            shot.lifetime = .keepAlways
            add(shot)
        }
    }

    /// Баннер при открытом чате — только у SOS.
    func testPushKind() {
        XCTAssertTrue(MessageNotifications.isSos(["inly": ["kind": "message", "sos": "on"]]))
        XCTAssertFalse(MessageNotifications.isSos(["inly": ["kind": "message", "sos": "off"]]))
        XCTAssertFalse(MessageNotifications.isSos(["inly": ["kind": "message"]]))
    }

    /// Открытый чат снимает только свой SOS (ERR-0390).
    func testSilencesOnlyOpenChat() {
        let id = "8dbf1686-527c-4bfb-bf3f-dc3733c34df4"
        XCTAssertTrue(MessageNotifications.isSos(["inly": ["kind": "message", "sos": "on", "contact_id": id]], of: id.uppercased()))
        XCTAssertFalse(MessageNotifications.isSos(["inly": ["kind": "message", "sos": "on", "contact_id": id]], of: UUID().uuidString))
        XCTAssertFalse(MessageNotifications.isSos(["inly": ["kind": "message", "sos": "off", "contact_id": id]], of: id))
    }
}
