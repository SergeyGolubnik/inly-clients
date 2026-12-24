//
//  LiveLocationTests.swift
//  Inly · Тесты
//
//  Что делает: проверяет трансляцию геопозиции: частоту, остановку, срок, перезапуск, отказ сервера и состав группы.
//  Зачем: после «Остановить» и после любой причины конца точка больше не уходит (C-0118, ADR-105).
//  Связи: LiveLocationController, LiveJournal, MessagesService, FakeMessagesBackend.
//

import XCTest
@testable import GlassesVoice

/// Тесты трансляции; время и точки двигает сам тест.
@MainActor
final class LiveLocationTests: XCTestCase {
    /// Управляемый источник точек.
    private final class Source: LocationSource {
        /// Разрешение.
        var allowed = LocationAccess.precise
        /// Разрешение сейчас.
        func access() -> LocationAccess { allowed }
        /// Включена.
        func isEnabled() async -> Bool { true }
        /// Запрос.
        func request() async -> LocationAccess { allowed }
        /// Одна точка для листа.
        func fixes(background: Bool) -> AsyncStream<LocationFix> {
            AsyncStream { $0.yield(LocationFix(latitude: 1, longitude: 2, accuracy: 5, at: Date())) }
        }
    }

    /// Сервер.
    private let backend = FakeMessagesBackend()
    /// История в памяти.
    private let store = MessagesStore(fileURL: nil)
    /// Источник.
    private let source = Source()
    /// Часы.
    private var now = Date(timeIntervalSince1970: 1_797_962_700)
    /// Чат доступен.
    private var allowed = true
    /// Журнал на диске.
    private var url: URL!
    /// Сервис сообщений.
    private var messages: MessagesService!
    /// Трансляции.
    private var live: LiveLocationController!

    /// Новый журнал и сервис.
    override func setUp() async throws {
        url = FileManager.default.temporaryDirectory.appendingPathComponent("\(UUID().uuidString)/live.json")
        messages = MessagesService(backend: backend, store: store, now: { [unowned self] in now })
        live = controller()
        live.onForeground()
    }

    /// Убирает журнал и таймеры.
    override func tearDown() async throws {
        messages.cleaner.stop()
        try? FileManager.default.removeItem(at: url.deletingLastPathComponent())
    }

    /// Контроллер поверх того же журнала — как после перезапуска.
    private func controller() -> LiveLocationController {
        LiveLocationController(messages: messages, source: source, journal: LiveJournal(url: url),
                               audience: LiveAudience(allows: { [unowned self] _ in allowed }, members: { _ in ["bob"] }), runsLoops: false)
    }

    /// Точка в текущий момент.
    private func fix(_ latitude: Double) -> LocationFix { LocationFix(latitude: latitude, longitude: 13, accuracy: 10, at: now) }

    /// Строка истории.
    private func row(_ chat: String = "a") throws -> ChatMessage { try XCTUnwrap(store.messages(for: chat).last) }

    /// Начать на 15 минут.
    private func begin(_ chat: String = "a") async {
        _ = await live.start(in: chat, text: "📍", fix(52), seconds: 900)
        live.reconcile()
    }

    /// Сдвинуться через `seconds`.
    private func move(_ seconds: TimeInterval, _ latitude: Double) async {
        now += seconds
        await live.take(fix(latitude))
    }

    /// Частые точки не уходят, заметный сдвиг уходит; в открытых полях координат нет.
    func testSendsOnlyUsefulPoints() async throws {
        await begin()
        let sent = try XCTUnwrap(backend.sent.first)
        XCTAssertNil(sent.body["location"])
        // Случайный client_id сам может содержать «52».
        XCTAssertFalse(sent.body.filter { $0.key != "client_id" }.description.contains("52"), "\(sent.body)")
        await move(6, 53)
        XCTAssertTrue(backend.locations.isEmpty, "слишком скоро")
        await move(60, 54)
        XCTAssertEqual(backend.locations.last?.location.latitude, 54)
        XCTAssertEqual(try row().location?.latitude, 54)
        XCTAssertEqual(store.messages(for: "a").count, 1)
        let long = await live.start(in: "a", text: "📍", fix(1), seconds: 86_400)
        XCTAssertNotNil(long, "дольше восьми часов нельзя")
    }

    /// «Остановить» без сети: координаты стёрты сразу, конец уходит позже, точек больше нет.
    func testStopIsFinalEvenOffline() async throws {
        await begin()
        backend.actionFailure = .network("offline")
        live.stop(try XCTUnwrap(live.running(in: "a")).clientID)
        XCTAssertNil(live.running(in: "a"))
        XCTAssertEqual(try row().location?.hasPoint, false)
        await live.finishStopped()
        XCTAssertEqual(live.shares.count, 1, "конец ждёт сети")
        await move(60, 55)
        XCTAssertTrue(backend.locations.allSatisfy { $0.location.ended })
        backend.actionFailure = nil
        let reopened = controller()
        await reopened.finishStopped()
        XCTAssertTrue(reopened.shares.isEmpty)
        XCTAssertEqual(backend.locations.last?.location.ended, true)
        XCTAssertFalse(FileManager.default.fileExists(atPath: url.path))
    }

    /// Срок, запрет геопозиции, недоступный чат и удаление переписки прекращают передачу.
    func testEveryReasonStops() async throws {
        let reasons: [() -> Void] = [
            { self.now += 901 }, { self.source.allowed = .none }, { self.allowed = false },
            { self.store.remove(id: self.store.messages(for: "a").last!.id, contactID: "a") },
        ]
        for reason in reasons {
            await begin()
            XCTAssertNotNil(live.running(in: "a"))
            reason()
            await live.tick()
            XCTAssertNil(live.running(in: "a"))
            source.allowed = .precise
            allowed = true
            await live.finishStopped()
        }
        XCTAssertTrue(backend.locations.allSatisfy { $0.location.ended })
    }

    /// После перезапуска передача продолжается только с открытого экрана.
    func testResumesFromTheScreen() async throws {
        await begin()
        let reopened = controller()
        XCTAssertTrue(reopened.running.isEmpty)
        now += 60
        await reopened.take(fix(56))
        XCTAssertTrue(backend.locations.isEmpty)
        reopened.onForeground()
        now += 60
        await reopened.take(fix(57))
        XCTAssertEqual(backend.locations.last?.location.latitude, 57)
    }

    /// Отказ сервера завершает, обрыв сети — нет.
    func testRefusalEndsNetworkDoesNot() async throws {
        await begin()
        backend.actionFailure = .network("offline")
        await move(60, 54)
        XCTAssertNotNil(live.running(in: "a"))
        backend.actionFailure = .server(code: "message_not_found", status: 404)
        await move(60, 55)
        XCTAssertNil(live.running(in: "a"))
        XCTAssertEqual(try row().location?.ended, true)
    }

    /// В группе точка идёт тем, кто был при начале.
    func testGroupKeepsStartingMembers() async throws {
        let chat = GroupChat.key("11111111-0000-4000-8000-000000000001")
        await begin(chat)
        await move(60, 54)
        XCTAssertEqual(backend.locations.last?.members, ["bob"])
    }

    /// Лист: точка для предпросмотра, одна отправка, закрытие прекращает поиск.
    func testSheetSendsOnce() async throws {
        let geo = ChatGeo(live: live, contactID: "a", canPost: { [unowned self] in allowed }, notice: { _ in })
        allowed = false
        geo.open()
        XCTAssertFalse(geo.sheetShown)
        allowed = true
        geo.open()
        for _ in 0..<50 where geo.fix == nil { try await Task.sleep(for: .milliseconds(20)) }
        XCTAssertNotNil(geo.fix)
        XCTAssertTrue(backend.sent.isEmpty, "до нажатия ничего не уходит")
        await geo.start(seconds: 900)
        XCTAssertFalse(geo.sheetShown)
        XCTAssertEqual(backend.sent.count, 1)
        XCTAssertNotNil(geo.running)
        geo.stop()
        XCTAssertNil(geo.running)
    }
}
