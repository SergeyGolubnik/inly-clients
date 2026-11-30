//
//  FakeCallBackend.swift
//  Inly · Тесты звонков
//
//  Что делает: сервер звонков без сети: отдаёт заданный билет или отказ, запоминает заявки и намерения
//  (answer/decline/hangup), отдаёт состояния звонка.
//  Зачем: CallEngine проверяется без сервера (план «Общение», §11).
//  Связи: CallBackendProviding; тесты CallEngineTests, CallEngineSystemTests, CallSignalClientTests.
//

import Foundation
@testable import GlassesVoice

/// Сервер звонков для тестов.
@MainActor
final class FakeCallBackend: CallBackendProviding {
    /// Билет, который вернёт создание звонка.
    var ticket = CallTicket(callID: "11111111-2222-4333-8444-555555555555", state: "created",
                            relayURL: URL(string: "wss://example.test/v1/calls/1/ws")!, maxSeconds: 3300)
    /// Отказ создания (вместо билета).
    var createFailure: CallFailure?
    /// Что случится, пока ответ «в пути» (тест кладёт трубку во время ответа).
    var whileAnswering: (@MainActor () -> Void)?
    /// Заявки на звонки.
    private(set) var requests: [CallRequest] = []
    /// Намерения: «answer id», «decline id», «hangup id».
    private(set) var actions: [String] = []

    /// Создание звонка.
    func createCall(_ request: CallRequest) async throws -> CallTicket {
        requests.append(request)
        if let createFailure { throw createFailure }
        return ticket
    }
    /// Ответ.
    func answerCall(id: String) async throws -> URL { actions.append("answer \(id)"); whileAnswering?(); return ticket.relayURL }
    /// Отклонение.
    func declineCall(id: String) async { actions.append("decline \(id)") }
    /// Отбой.
    func hangupCall(id: String) async { actions.append("hangup \(id)") }
    /// Состояние звонка, которое вернёт сервер (входящий: ещё звонит или закончился).
    var callStates: [String: CallServerState] = [:]
    /// Запросы состояния.
    private(set) var stateQueries = 0
    /// Состояние звонка.
    func callState(id: String) async throws -> CallServerState {
        stateQueries += 1
        guard let state = callStates[id] else { throw CallFailure.network("no state") }
        return state
    }
    /// Токен устройства.
    func relayToken() async throws -> String { "device-token" }
    /// ICE-серверы, которые вернёт сервер (видео).
    var ice = VideoIceConfig(servers: [.init(urls: ["stun:stun.example.test:3478"], username: nil, credential: nil)])
    /// Запросы ICE-серверов (id звонков).
    private(set) var iceQueries: [String] = []
    /// ICE-серверы видео.
    func iceServers(callID: String) async throws -> VideoIceConfig { iceQueries.append(callID); return ice }
}
