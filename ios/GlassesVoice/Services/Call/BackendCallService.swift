//
//  BackendCallService.swift
//  Inly · Сервисы / Звонки
//
//  Что делает: боевой сервер звонков для CallEngine поверх BackendSessionClient: клиент создаётся на каждый запрос
//  (адрес и токен могли смениться в Настройках).
//  Зачем: CallEngine видит только протокол CallBackendProviding (фейк в тестах).
//  Связи: CallBackendProviding, BackendSessionClient+Calls, AppContainer.
//

import Foundation

/// Боевой сервер звонков поверх клиента Inly.
@MainActor
final class BackendCallService: CallBackendProviding {
    /// Клиент сервера на момент запроса (nil — сервер не настроен).
    private let client: () -> BackendSessionClient?

    /// Сервер звонков над фабрикой клиентов.
    init(client: @escaping () -> BackendSessionClient?) {
        self.client = client
    }

    /// Клиент или отказ «не настроено».
    private func backend() throws -> BackendSessionClient {
        guard let backend = client() else { throw CallFailure.notConfigured }
        return backend
    }

    /// Создаёт звонок.
    func createCall(_ request: CallRequest) async throws -> CallTicket {
        try await backend().createCall(request)
    }

    /// Отвечает и возвращает адрес реле.
    func answerCall(id: String) async throws -> URL {
        let object = try await backend().callAction("answer", callID: id)
        guard let url = (object["ws_url"] as? String).flatMap(URL.init(string:)) else { throw CallFailure.server(code: "bad_response", status: 200) }
        return url
    }

    /// Отклоняет.
    func declineCall(id: String) async {
        _ = try? await backend().callAction("decline", callID: id)
    }

    /// Кладёт трубку.
    func hangupCall(id: String) async {
        _ = try? await backend().callAction("hangup", callID: id)
    }

    /// Состояние звонка.
    func callState(id: String) async throws -> CallServerState {
        try await backend().callState(callID: id)
    }

    /// Токен устройства.
    func relayToken() async throws -> String {
        try await backend().deviceTokenForRelay()
    }

    /// ICE-серверы видео звонка.
    func iceServers(callID: String) async throws -> VideoIceConfig {
        try await backend().iceServers(callID: callID)
    }
}
