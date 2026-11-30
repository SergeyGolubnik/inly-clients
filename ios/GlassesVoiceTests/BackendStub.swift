//
//  BackendStub.swift
//  Inly · Юнит-тесты: сервер Inly на заглушке сети
//
//  Что делает: клиент сервера на `StubURLProtocol` (ни одного настоящего запроса), обработчик, выпускающий сессии
//  `s1`, `s2`, …, разбор отправленного (какие ключи выпущены, какие сессии закрыты с 0 с) и ожидание условия.
//  Зачем: тесты денежных путей движков (ERR-0101…0104) проверяют, что выпущенная и не начатая сессия закрывается на
//  сервере (`UsageReporter.endUnstarted` → `v1/usage` с `ended` и 0 с), — без сети и без платных сессий.
//  Связи: BackendSessionClient, StubURLProtocol (BackendSessionClientTests), UsageReporter, BackendEndpoint;
//  AssistantEngineTests.
//

import Foundation
import os
@testable import GlassesVoice

/// Сервер Inly на заглушке сети.
enum BackendStub {
    /// Путь выпуска ключа Realtime.
    static let sessionPath = "/" + BackendEndpoint.session
    /// Путь отчёта о расходе.
    static let usagePath = "/" + BackendEndpoint.usage

    /// Клиент владельца (APP_TOKEN — без регистрации устройства) на заглушке сети.
    static func client() -> BackendSessionClient {
        // Сессия URL, все запросы которой обрабатывает заглушка.
        let configuration = URLSessionConfiguration.ephemeral
        configuration.protocolClasses = [StubURLProtocol.self]
        return BackendSessionClient(baseURL: URL(string: "https://stub.invalid")!, appToken: "owner-test",
                                    urlSession: URLSession(configuration: configuration))
    }

    /// Обработчик заглушки: каждый выпуск ключа отвечает новой сессией `s1`, `s2`, …; `hold` держит ответ выпуска,
    /// пока тест не отпустит семафор (не дольше 5 с); выпуски с номерами из `refused` отвечают 402 «баланс пуст»
    /// (сессия не создаётся); остальные запросы — пустой JSON.
    static func handler(hold: DispatchSemaphore? = nil, refused: Set<Int> = []) -> (URLRequest) -> (Int, Data) {
        // Счётчик выпущенных сессий (запросы идут из разных потоков).
        let counter = OSAllocatedUnfairLock(initialState: 0)
        return { request in
            guard request.url?.path == sessionPath else { return json([:]) }
            if let hold { _ = hold.wait(timeout: .now() + 5) }
            // Номер этой сессии.
            let number = counter.withLock { value -> Int in
                value += 1
                return value
            }
            if refused.contains(number) { return (402, try! JSONSerialization.data(withJSONObject: ["error": "balance_empty"])) }
            return json(["client_secret": "ek_s\(number)", "model": "gpt-realtime", "session_id": "s\(number)"])
        }
    }

    /// Ответ 200 с JSON-телом.
    static func json(_ object: [String: Any]) -> (Int, Data) {
        (200, try! JSONSerialization.data(withJSONObject: object))
    }

    /// Тела запросов по пути `path`.
    static func bodies(at path: String) -> [[String: Any]] {
        zip(StubURLProtocol.paths, StubURLProtocol.bodies).compactMap { entry in
            guard entry.0 == path else { return nil }
            return (try? JSONSerialization.jsonObject(with: entry.1)) as? [String: Any]
        }
    }

    /// Виды выпущенных ключей по порядку (`nil` — ключ ассистента, `transcription`).
    static var mintedKinds: [String?] { bodies(at: sessionPath).map { $0["kind"] as? String } }

    /// Сессии, закрытые как не начатые: финальный отчёт с 0 с.
    static var endedUnstarted: [String] {
        bodies(at: usagePath).compactMap { body in
            guard body["ended"] as? Bool == true, (body["seconds_total"] as? NSNumber)?.intValue == 0 else { return nil }
            return body["session_id"] as? String
        }
    }

    /// Ждёт условия (опрос каждые 20 мс, не дольше `timeout` с); истина — условие выполнилось.
    @MainActor
    static func waitUntil(timeout: TimeInterval = 5, _ condition: () -> Bool) async -> Bool {
        // Срок ожидания.
        let deadline = Date().addingTimeInterval(timeout)
        while !condition() {
            if Date() > deadline { return false }
            try? await Task.sleep(nanoseconds: 20_000_000)
        }
        return true
    }
}
