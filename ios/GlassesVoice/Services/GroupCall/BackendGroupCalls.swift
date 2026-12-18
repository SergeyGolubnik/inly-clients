//
//  BackendGroupCalls.swift
//  Inly · Сервисы / Групповые звонки
//
//  Что делает: маршруты групповых звонков на сервере Inly через `BackendSessionClient` (токен устройства, повтор
//  после 401); не 2xx — `GroupCallError` с кодом сервера.
//  Зачем: менеджер звонков и тесты не знают об HTTP (в тестах — фейк протокола).
//  Связи: GroupCallsBackend (протокол), BackendSessionClient+Calls (`callsRequest`), AppContainer.
//

import Foundation

/// Сервер групповых звонков через `BackendSessionClient`.
@MainActor
final class BackendGroupCalls: GroupCallsBackend {
    /// Клиент сервера (nil — не зарегистрированы).
    private let client: () -> BackendSessionClient?

    /// Запоминает источник клиента.
    init(client: @escaping () -> BackendSessionClient?) {
        self.client = client
    }

    /// Старт или вход в идущий.
    func start(groupID: String, clientID: String, video: Bool) async throws -> GroupCallJoin {
        try await ticket("POST", "v1/groups/\(groupID)/calls", ["client_id": clientID, "kind": video ? "video" : "audio"])
    }

    /// Вход по пушу или баннеру.
    func join(callID: String) async throws -> GroupCallJoin {
        try await ticket("POST", "v1/group-calls/\(callID)/join", [:])
    }

    /// Отказ (ошибку некому показать — в журнал).
    func decline(callID: String) async {
        do { _ = try await request("POST", "v1/group-calls/\(callID)/decline", [:]) } catch {
            AppLog.shared.note(.talk, "звонок группы: отказ не ушёл (\((error as? GroupCallError)?.code ?? "?"))")
        }
    }

    /// Выход (ошибку некому показать — в журнал; сервер закроет по вебхуку).
    func leave(callID: String) async {
        do { _ = try await request("POST", "v1/group-calls/\(callID)/leave", [:]) } catch {
            AppLog.shared.note(.talk, "звонок группы: выход не ушёл (\((error as? GroupCallError)?.code ?? "?"))")
        }
    }

    /// Идущий звонок группы.
    func active(groupID: String) async throws -> GroupCallInfo? {
        let object = try await request("GET", "v1/groups/\(groupID)/calls/active", nil)
        return (object["call"] as? [String: Any]).flatMap(GroupCallInfo.init(json:))
    }

    /// Запрос с билетом в ответе.
    private func ticket(_ method: String, _ path: String, _ body: [String: Any]) async throws -> GroupCallJoin {
        guard let join = GroupCallJoin(json: try await request(method, path, body)) else { throw GroupCallError(code: "bad_response") }
        return join
    }

    /// Запрос: 2xx — тело, иначе `GroupCallError` с кодом сервера.
    private func request(_ method: String, _ path: String, _ body: [String: Any]?) async throws -> [String: Any] {
        guard let client = client() else { throw GroupCallError.network }
        let reply: BackendSessionClient.CallsReply
        do { reply = try await client.callsRequest(method, path, body: body) } catch { throw GroupCallError.network }
        guard (200..<300).contains(reply.status) else {
            throw GroupCallError(code: reply.object["code"] as? String ?? "http_\(reply.status)", status: reply.status)
        }
        return reply.object
    }
}
