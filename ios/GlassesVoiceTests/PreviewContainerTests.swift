//
//  PreviewContainerTests.swift
//  Inly · Юнит-тесты: превью
//
//  Что делает: создаёт `AppContainer.preview`, читает его сервисы, перечитывает флаги сервера и меняет настройки —
//  под URLProtocol, который считает любой сетевой запрос. Ожидается 0 запросов.
//  Зачем: превью (ADR-0009, решение 9) не ходят в сеть, не трогают микрофон и Keychain и не тратят деньги.
//  Связи: AppContainer+Preview, StubSessionClientFactory, PreviewMicrophonePermission.
//

import XCTest
@testable import GlassesVoice

/// Контейнер превью работает без сети.
@MainActor
final class PreviewContainerTests: XCTestCase {
    /// Перехватывает сетевые запросы.
    override func setUp() {
        super.setUp()
        CountingURLProtocol.requests = 0
        URLProtocol.registerClass(CountingURLProtocol.self)
    }

    /// Снимает перехват.
    override func tearDown() {
        URLProtocol.unregisterClass(CountingURLProtocol.self)
        super.tearDown()
    }

    /// Контейнер превью: режим превью, сервисы на месте, 0 сетевых запросов.
    func testPreviewContainerMakesNoRequests() async {
        // Контейнер превью.
        let container = AppContainer.preview()
        XCTAssertEqual(container.mode, .preview)
        XCTAssertEqual(container.settings.backendURL?.host, "inly.chat")
        XCTAssertEqual(container.calls.phase, .idle)
        container.launch()
        container.settingsChanged()
        await container.features.refresh()
        XCTAssertEqual(CountingURLProtocol.requests, 0, "previews never touch the network")
    }

    /// Два превью подряд не делят состояние: настройки начинаются с чистого набора.
    func testEachPreviewStartsFresh() {
        // Первое превью меняет адрес сервера.
        AppContainer.preview().settings.updateAppToken("owner")
        // Второе превью — снова без токена.
        XCTAssertFalse(AppContainer.preview().settings.hasOwnerToken)
        XCTAssertEqual(CountingURLProtocol.requests, 0)
    }
}

/// URLProtocol, который считает запросы и валит их.
private final class CountingURLProtocol: URLProtocol {
    /// Сколько запросов пытались выполнить.
    nonisolated(unsafe) static var requests = 0

    /// Перехватывает любой запрос.
    override class func canInit(with request: URLRequest) -> Bool {
        requests += 1
        return true
    }

    /// Запрос как есть.
    override class func canonicalRequest(for request: URLRequest) -> URLRequest { request }

    /// Сразу ошибка соединения.
    override func startLoading() {
        client?.urlProtocol(self, didFailWithError: URLError(.notConnectedToInternet))
    }

    /// Нечего останавливать.
    override func stopLoading() {}
}
