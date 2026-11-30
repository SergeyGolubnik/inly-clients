//
//  AsyncTimeoutTests.swift
//  Inly · Тесты утилит ядра
//
//  Что делает: проверяет `withTimeout`: быстрый результат возвращается, медленная операция отменяется по сроку,
//  ошибка операции проходит как есть.
//  Зачем: общий таймаут заменяет копии TaskGroup + sleep; на нём держится ожидание фото камеры (ERR-0032).
//  Связи: withTimeout, AsyncTimeoutError.
//

import XCTest
@testable import GlassesVoice

/// Поведение `withTimeout`.
final class AsyncTimeoutTests: XCTestCase {
    /// Ошибка-метка для проверки проброса.
    private struct Marker: Error {}

    /// Операция успела — результат возвращается.
    func testFastOperationReturnsItsResult() async throws {
        let value = try await withTimeout(seconds: 2) { 42 }
        XCTAssertEqual(value, 42)
    }

    /// Операция не успела — `AsyncTimeoutError` примерно через срок, операция отменена.
    func testSlowOperationTimesOutAndIsCancelled() async {
        let started = Date()
        do {
            _ = try await withTimeout(seconds: 0.1) { () -> Int in
                try await Task.sleep(nanoseconds: 5_000_000_000)
                return 1
            }
            XCTFail("expected a timeout")
        } catch {
            XCTAssertEqual(error as? AsyncTimeoutError, AsyncTimeoutError(seconds: 0.1))
        }
        XCTAssertLessThan(Date().timeIntervalSince(started), 1)
    }

    /// Ошибка самой операции пробрасывается без изменений.
    func testOperationErrorPassesThrough() async {
        do {
            _ = try await withTimeout(seconds: 2) { () -> Int in throw Marker() }
            XCTFail("expected the operation's error")
        } catch {
            XCTAssertTrue(error is Marker)
        }
    }
}
