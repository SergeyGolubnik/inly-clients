//
//  StubURLProtocol.swift
//  Inly · Юнит-тесты: заглушка сети
//
//  Что делает: URLProtocol, который отвечает обработчиком теста и запоминает пути и тела запросов — ни одного
//  настоящего запроса.
//  Зачем: тесты клиента сервера, журнала и денежных путей движков проверяют запросы без сети и платных сессий.
//  Связи: BackendSessionClientTests, BackendStub, AssistantEngineTests, AppLogTests,
//  RealtimeDefaultsTests. Вынесен из BackendSessionClientTests.swift (один тип — один файл, 24.09).
//

import XCTest
@testable import GlassesVoice

/// Заглушка сети: отвечает обработчиком теста и запоминает пути запросов.
final class StubURLProtocol: URLProtocol {
    /// Замок общих полей заглушки (запросы идут из разных потоков).
    private static let lock = NSLock()
    /// Обработчик запроса: статус и тело ответа.
    private static var storedHandler: ((URLRequest) -> (Int, Data))?
    /// Пути запросов по порядку.
    private static var storedPaths: [String] = []
    /// Тела запросов по порядку.
    private static var storedBodies: [Data] = []

    /// Обработчик текущего теста.
    static var handler: ((URLRequest) -> (Int, Data))? {
        get { lock.lock(); defer { lock.unlock() }; return storedHandler }
        set { lock.lock(); storedHandler = newValue; lock.unlock() }
    }

    /// Пути запросов по порядку.
    static var paths: [String] {
        lock.lock(); defer { lock.unlock() }
        return storedPaths
    }

    /// Тела запросов по порядку.
    static var bodies: [Data] {
        lock.lock(); defer { lock.unlock() }
        return storedBodies
    }

    /// Сброс между тестами.
    static func reset() {
        lock.lock(); storedHandler = nil; storedPaths = []; storedBodies = []; lock.unlock()
    }

    /// Тело запроса: URLSession отдаёт его протоколу потоком, а не `httpBody`.
    private static func body(of request: URLRequest) -> Data {
        guard let stream = request.httpBodyStream else { return request.httpBody ?? Data() }
        stream.open()
        defer { stream.close() }
        // Прочитанное тело и буфер чтения.
        var data = Data()
        var buffer = [UInt8](repeating: 0, count: 4096)
        while stream.hasBytesAvailable {
            // Сколько байт прочитано за шаг.
            let count = stream.read(&buffer, maxLength: buffer.count)
            if count <= 0 { break }
            data.append(buffer, count: count)
        }
        return data
    }

    /// Заглушка берёт любой запрос своей сессии.
    override class func canInit(with request: URLRequest) -> Bool { true }

    /// Запрос как есть.
    override class func canonicalRequest(for request: URLRequest) -> URLRequest { request }

    /// Отвечает обработчиком теста.
    override func startLoading() {
        Self.lock.lock()
        Self.storedPaths.append(request.url?.path ?? "")
        Self.storedBodies.append(Self.body(of: request))
        Self.lock.unlock()
        // Ответ обработчика (без обработчика — 500).
        let (status, body) = Self.handler?(request) ?? (500, Data())
        let response = HTTPURLResponse(url: request.url!, statusCode: status, httpVersion: "HTTP/1.1",
                                       headerFields: ["Content-Type": "application/json"])!
        client?.urlProtocol(self, didReceive: response, cacheStoragePolicy: .notAllowed)
        client?.urlProtocol(self, didLoad: body)
        client?.urlProtocolDidFinishLoading(self)
    }

    /// Остановка не требует действий.
    override func stopLoading() {}
}

