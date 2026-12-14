//
//  HTTPGroupsBackend.swift
//  Inly · Группы
//
//  Что делает: HTTP-реализация GroupsBackend через клиент сессии.
//  Зачем: токен и повтор после 401 остаются в BackendSessionClient.
//  Связи: BackendSessionClient.callsRequest, GroupFailure.
//

import Foundation

/// HTTP-реализация через клиент сессии.
@MainActor
final class HTTPGroupsBackend: GroupsBackend {
    /// Клиент сессии (nil — нет токена).
    private let client: () -> BackendSessionClient?

    /// Запоминает источник клиента сессии.
    init(client: @escaping () -> BackendSessionClient?) {
        self.client = client
    }

    /// Запрос к маршруту групп: тело ответа; не 2xx — GroupFailure по коду.
    func call(_ method: String, _ path: String, _ body: [String: Any]?) async throws -> [String: Any] {
        guard let backend = client() else { throw GroupFailure.network }
        let reply: BackendSessionClient.CallsReply
        do { reply = try await backend.callsRequest(method, path, body: body) } catch { throw GroupFailure.network }
        guard (200..<300).contains(reply.status) else { throw GroupFailure(code: reply.object["code"] as? String) }
        return reply.object
    }

    /// Группа и участники.
    func get(_ id: String) async throws -> GroupEntry {
        let o = try await call("GET", "v1/groups/\(id)", nil)
        guard let group = ChatGroup(json: o["group"]) else { throw GroupFailure.other }
        return GroupEntry(group: group, members: (o["members"] as? [Any] ?? []).compactMap(GroupMember.init(json:)))
    }

    /// id моих групп и каналов.
    func list() async throws -> [String] {
        ((try await call("GET", "v1/groups?kinds=group,channel", nil))["groups"] as? [Any] ?? []).compactMap { ChatGroup(json: $0)?.id }
    }
}
