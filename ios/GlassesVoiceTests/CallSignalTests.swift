//
//  CallSignalTests.swift
//  Inly · Тесты звонков
//
//  Что делает: разбор сигналов реле, снимок JSON команд, отказы сервера по `code`, билет звонка, тело заявки.
//  Зачем: контракт backend/API.md «Реле» и «Звонки» — одинаковый у сервера и приложения (план «Общение», §11).
//  Связи: CallSignal, CallCommand, CallFailure, CallTicket, CallRequest.
//

import XCTest
@testable import GlassesVoice

/// Тесты сигналинга звонка.
final class CallSignalTests: XCTestCase {
    /// Сигналы сервера по типам; неизвестный тип пропускается.
    func testParsesServerSignals() {
        XCTAssertEqual(CallSignal.parse(["type": "hello", "leg": "callee", "state": "ringing", "max_seconds": 3300]),
                       .hello(leg: "callee", state: CallServerState(state: "ringing", maxSeconds: 3300)))
        XCTAssertEqual(CallSignal.parse(["type": "state", "state": "ended", "reason": "hangup_caller", "charged_cents": 145]),
                       .state(CallServerState(state: "ended", reason: "hangup_caller", chargedCents: 145)))
        XCTAssertEqual(CallSignal.parse(["type": "peer_restored"]), .peerJoined(restored: true))
        XCTAssertNil(CallSignal.parse(["type": "mode", "reason": "balance"]), "старый сигнал перевода больше не разбирается")
        XCTAssertEqual(CallSignal.parse(["type": "reserve_warning", "seconds_left": 60]), .warning(kind: "reserve_warning", secondsLeft: 60))
        XCTAssertEqual(CallSignal.parse(["type": "subtitle", "from": "caller", "dir": "out", "text": "Hola", "final": true]),
                       .subtitle(from: "caller", dir: "out", text: "Hola", final: true))
        XCTAssertNil(CallSignal.parse(["type": "pong"]))
        XCTAssertNil(CallSignal.parse(["type": "message", "text": "2.0-B"]), "новые типы старым сборкам не мешают")
        XCTAssertEqual(CallEndReason.from(server: "wait_timeout"), .waitTimeout)
        XCTAssertEqual(CallEndReason.from(server: "something_new"), .error)
        XCTAssertTrue(CallEndReason.lostConnection.allowsRecallByLink)
    }

    /// Снимок JSON команд (ключи по алфавиту).
    func testCommandJSONSnapshot() {
        XCTAssertEqual(CallCommand.answer.text, #"{"type":"answer"}"#)
        XCTAssertEqual(CallCommand.hold(true).text, #"{"type":"hold"}"#)
        XCTAssertEqual(CallCommand.hold(false).text, #"{"type":"resume"}"#)
        XCTAssertEqual(CallCommand.mute(true).text, #"{"on":true,"type":"mute"}"#)
    }

    /// Отказы сервера → `CallFailure` с паузой повтора.
    func testFailuresFromServerCodes() {
        XCTAssertEqual(CallFailure.from(status: 402, code: "balance_low", retryAfter: nil), .balanceLow)
        XCTAssertEqual(CallFailure.from(status: 429, code: "server_busy", retryAfter: 30), .serverBusy(retryAfter: 30))
        XCTAssertEqual(CallFailure.from(status: 429, code: "traffic_limit", retryAfter: nil), .freeLimit(retryAfter: 60))
        XCTAssertEqual(CallFailure.from(status: 409, code: "callee_unreachable", retryAfter: nil), .unreachable)
        XCTAssertEqual(CallFailure.from(status: 500, code: nil, retryAfter: nil), .server(code: "http_500", status: 500))
    }

    /// Билет из ответа сервера и тело заявки по ссылке.
    func testTicketAndRequestBody() throws {
        let ticket = try XCTUnwrap(CallTicket(json: ["call_id": "c1", "state": "created", "ws_url": "wss://inly.chat/v1/calls/c1/ws",
                                                     "url": "https://inly.chat/c/7K2M9QXA", "code": "7K2M9QXA", "max_seconds": 3300]))
        XCTAssertEqual(ticket.link?.absoluteString, "https://inly.chat/c/7K2M9QXA")
        XCTAssertEqual(ticket.maxSeconds, 3300)
        XCTAssertNil(CallTicket(json: ["call_id": "c1"]), "без адреса реле билета нет")
        let request = CallRequest(target: .link(code: nil), label: "Аня")
        XCTAssertEqual(request.body["to"] as? [String: Bool], ["link": true])
        XCTAssertEqual(request.body.keys.sorted(), ["client_id", "kind", "label", "preview_name", "to"],
                       "языков звонка в теле заявки нет")
        let again = CallRequest(target: .link(code: "7K2M9QXA"))
        XCTAssertEqual((again.body["to"] as? [String: Any])?["code"] as? String, "7K2M9QXA")
    }
}
