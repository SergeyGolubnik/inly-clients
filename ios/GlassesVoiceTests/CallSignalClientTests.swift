//
//  CallSignalClientTests.swift
//  Inly · Тесты звонков
//
//  Что делает: клиент сигналинга — hello и прочие JSON-кадры разбираются в сигналы, команды уходят только при
//  открытом сокете, переподключение после обрыва тем же токеном, отказ сервера (4xxx) без повторов, конец ожидания
//  (grace), конец звонка закрывает сокет.
//  Зачем: план «Общение», §4.2 «Ноги»: обрыв сокета не рвёт звонок, отказ не крутит попытки.
//  Связи: CallSignalClient, FakeCallTransport.
//

import XCTest
@testable import GlassesVoice

/// Тесты клиента сигналинга.
@MainActor
final class CallSignalClientTests: XCTestCase {
    /// Даёт отработать отложенным задачам.
    private func settle() async {
        for _ in 0..<20 { await Task.yield() }
    }

    /// JSON-кадры сервера разбираются в сигналы; команды уходят только при открытом сокете.
    func testSignalsAndCommands() async {
        let transport = FakeCallTransport()
        let client = CallSignalClient(transport: transport, delays: [0], grace: 30)
        // Принятые сигналы.
        var signals: [CallSignal] = []
        client.onSignal = { signals.append($0) }
        client.connect(url: URL(string: "wss://example.test/ws")!, token: "t")
        client.send(.hangup)
        XCTAssertTrue(transport.texts.isEmpty, "до открытия команды не копятся")
        transport.open()
        XCTAssertEqual(client.link, .open)
        transport.deliver(["type": "hello", "leg": "caller", "state": "active"])
        transport.deliver(["type": "peer_degraded"])
        XCTAssertEqual(signals, [.hello(leg: "caller", state: CallServerState(state: "active")), .peerDegraded])
        client.send(.hangup)
        XCTAssertEqual(transport.commandTypes, ["hangup"])
    }

    /// Обрыв (1006) — переподключение тем же токеном; отказ (4004) — без повторов.
    func testReconnectAndRefusal() async {
        let transport = FakeCallTransport()
        let client = CallSignalClient(transport: transport, delays: [0], grace: 30)
        // Состояния соединения.
        var links: [CallSignalClient.Link] = []
        client.onLink = { links.append($0) }
        client.connect(url: URL(string: "wss://example.test/ws")!, token: "t")
        transport.open()
        transport.drop(code: 1006)
        XCTAssertEqual(client.link, .reconnecting)
        await settle()
        XCTAssertEqual(transport.connects.count, 2)
        XCTAssertEqual(transport.connects.last?.token, "t")
        transport.open()
        XCTAssertEqual(client.link, .open)
        transport.drop(code: 4004, reason: "call_ended")
        await settle()
        XCTAssertEqual(client.link, .refused(code: 4004))
        XCTAssertEqual(transport.connects.count, 2, "отказ сервера не повторяется")
        XCTAssertEqual(links, [.connecting, .open, .reconnecting, .open, .refused(code: 4004)])
    }

    /// Grace вышел — отказ (звонок закончится как потеря связи).
    func testGraceExpires() async {
        let transport = FakeCallTransport()
        let client = CallSignalClient(transport: transport, delays: [0], grace: 0)
        client.connect(url: URL(string: "wss://example.test/ws")!, token: "t")
        transport.open()
        transport.drop(code: 1006)
        XCTAssertEqual(client.link, .refused(code: 1006))
    }

    /// Конец звонка закрывает сокет.
    func testCloseClosesTransport() {
        let transport = FakeCallTransport()
        let client = CallSignalClient(transport: transport, delays: [0], grace: 30)
        client.connect(url: URL(string: "wss://example.test/ws")!, token: "t")
        transport.open()
        client.close()
        XCTAssertTrue(transport.closed)
        XCTAssertEqual(client.link, .closed)
    }
}
