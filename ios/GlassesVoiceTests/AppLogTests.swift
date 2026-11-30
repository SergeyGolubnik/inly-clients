//
//  AppLogTests.swift
//  Inly · Тесты журнала
//
//  Что делает: проверяет, что повторы одной строки ошибки доходят до очереди отчёта `LogReporter` одной строкой
//  со счётчиком — и до отправки, и после неё; отправка идёт через заглушку сети.
//  Зачем: повтор увеличивал счётчик и выходил до `LogReporter.observe` — серии ошибок не попадали на сервер
//  (ERR-0034).
//  Связи: AppLog (журнал без файла), LogReporter, BackendSessionClient + StubURLProtocol (BackendSessionClientTests).
//

import XCTest
@testable import GlassesVoice

/// Повторы ошибок в журнале и отчёт на сервер.
@MainActor
final class AppLogTests: XCTestCase {
    /// Сбрасывает заглушку сети после теста.
    override func tearDown() {
        StubURLProtocol.reset()
        super.tearDown()
    }

    /// Серия одинаковых ошибок — одна строка «×3» в очереди, с контекстом перед первой.
    func testRepeatedErrorsReachTheReportAsOneCountedLine() {
        let reporter = LogReporter()
        let log = AppLog(fileURL: nil, reporter: reporter)
        log.note(.talk, "контекст")
        for _ in 0..<3 { log.note(.error, "сбой") }
        XCTAssertEqual(reporter.queued.map(\.text), ["контекст", "сбой"])
        XCTAssertEqual(reporter.queued.last?.repeats, 3)
    }

    /// Повтор после отправки снова попадает в очередь (без повторного контекста), а отправленный текст несёт счётчик.
    func testRepeatAfterFlushIsQueuedAgain() async throws {
        // Тексты строк, которые ушли на сервер.
        var sentTexts: [String] = []
        StubURLProtocol.handler = { request in
            // Тело запроса журнала (заглушка получает его потоком).
            let body = request.httpBodyStream.map { stream -> Data in
                stream.open(); defer { stream.close() }
                var data = Data()
                var buffer = [UInt8](repeating: 0, count: 4096)
                while stream.hasBytesAvailable {
                    let count = stream.read(&buffer, maxLength: buffer.count)
                    if count <= 0 { break }
                    data.append(buffer, count: count)
                }
                return data
            } ?? request.httpBody ?? Data()
            let object = (try? JSONSerialization.jsonObject(with: body)) as? [String: Any]
            sentTexts += (object?["entries"] as? [[String: Any]] ?? []).compactMap { $0["text"] as? String }
            return (200, Data("{}".utf8))
        }
        let configuration = URLSessionConfiguration.ephemeral
        configuration.protocolClasses = [StubURLProtocol.self]
        let session = URLSession(configuration: configuration)
        let reporter = LogReporter()
        reporter.configure {
            BackendSessionClient(baseURL: URL(string: "https://stub.invalid")!, appToken: "owner", urlSession: session)
        }
        let log = AppLog(fileURL: nil, reporter: reporter)
        log.note(.error, "сбой")
        log.note(.error, "сбой")
        await reporter.flush()
        XCTAssertEqual(sentTexts, ["сбой ×2"])
        XCTAssertTrue(reporter.queued.isEmpty)

        log.note(.error, "сбой")
        XCTAssertEqual(reporter.queued.count, 1)
        XCTAssertEqual(reporter.queued.first?.repeats, 3)
    }
}
