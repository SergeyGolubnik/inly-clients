//
//  ChannelsBackend.swift
//  Inly · Каналы
//
//  Что делает: маршруты `/v1/channels/{id}/…` (channels.md): лента по `seq`, пост, правка, удаление, реакция, закреп,
//  прочитано, смена эпохи, запросы ключа. Отказ — GroupFailure по коду сервера.
//  Зачем: сервер хранит пост одной строкой (ADR-080) — отдельно от `/v1/messages`; ChannelService тестируется с фейком.
//  Связи: ChannelService; как ChannelsBackend.kt на Android.
//

import Foundation

/// Сервер каналов.
@MainActor
protocol ChannelsBackend: AnyObject {
    /// Новые и изменённые посты после `after` по возрастанию `seq`; второе — есть ещё.
    func posts(_ groupID: String, after: Int, limit: Int) async throws -> ([ChannelPostDTO], Bool)
    /// Пост или комментарий; повтор `client_id` — тот же пост.
    func create(_ groupID: String, clientID: String, ep: Int, body: String, parentID: String?, attachmentIDs: [String]?) async throws -> ChannelPostDTO
    /// Правка своего.
    func edit(_ groupID: String, postID: String, ep: Int, body: String) async throws -> ChannelPostDTO
    /// Удаление.
    func delete(_ groupID: String, postID: String) async throws -> ChannelPostDTO
    /// Моя реакция; nil — снять.
    func react(_ groupID: String, postID: String, emoji: String?) async throws -> ChannelPostDTO
    /// Закреп (owner/admin).
    func pin(_ groupID: String, postID: String, pinned: Bool) async throws -> ChannelPostDTO
    /// Прочитано до `num`.
    func read(_ groupID: String, num: Int) async throws
    /// Новая эпоха; `channel_epoch_stale` — другой автор успел.
    func epoch(_ groupID: String, ep: Int) async throws -> Int
    /// Моему устройству не хватает ключа.
    func requestKey(_ groupID: String) async throws
    /// (авторы) member_id тех, кому нужен ключ.
    func keyRequests(_ groupID: String) async throws -> [String]
    /// Ключи разосланы.
    func clearKeyRequests(_ groupID: String, _ memberIDs: [String]) async throws
}

/// ChannelsBackend по HTTP.
@MainActor
final class HTTPChannelsBackend: ChannelsBackend {
    private let client: () -> BackendSessionClient?

    init(client: @escaping () -> BackendSessionClient?) { self.client = client }

    func posts(_ groupID: String, after: Int, limit: Int) async throws -> ([ChannelPostDTO], Bool) {
        let o = try await call("GET", "\(base(groupID))/posts?after=\(after)&limit=\(limit)", nil)
        return ((o["posts"] as? [Any] ?? []).compactMap(ChannelPostDTO.init(json:)), o["has_more"] as? Bool ?? false)
    }

    func create(_ groupID: String, clientID: String, ep: Int, body: String, parentID: String?, attachmentIDs: [String]?) async throws -> ChannelPostDTO {
        var fields: [String: Any] = ["client_id": clientID, "ep": ep, "body": body]
        if let parentID { fields["parent_id"] = parentID }
        if let attachmentIDs { fields["attachment_ids"] = attachmentIDs }
        return try post(await call("POST", "\(base(groupID))/posts", fields))
    }

    func edit(_ groupID: String, postID: String, ep: Int, body: String) async throws -> ChannelPostDTO {
        try post(await call("PATCH", "\(base(groupID))/posts/\(postID)", ["ep": ep, "body": body]))
    }

    func delete(_ groupID: String, postID: String) async throws -> ChannelPostDTO {
        try post(await call("DELETE", "\(base(groupID))/posts/\(postID)", nil))
    }

    func react(_ groupID: String, postID: String, emoji: String?) async throws -> ChannelPostDTO {
        try post(await call("POST", "\(base(groupID))/posts/\(postID)/reaction", ["emoji": emoji ?? NSNull()]))
    }

    func pin(_ groupID: String, postID: String, pinned: Bool) async throws -> ChannelPostDTO {
        try post(await call("POST", "\(base(groupID))/posts/\(postID)/pin", ["pinned": pinned]))
    }

    func read(_ groupID: String, num: Int) async throws { _ = try await call("POST", "\(base(groupID))/read", ["num": num]) }

    func epoch(_ groupID: String, ep: Int) async throws -> Int {
        ((try await call("POST", "\(base(groupID))/epoch", ["ep": ep]))["ep"] as? NSNumber)?.intValue ?? ep
    }

    func requestKey(_ groupID: String) async throws { _ = try await call("POST", "\(base(groupID))/key-requests", nil) }

    func keyRequests(_ groupID: String) async throws -> [String] {
        let o = try await call("GET", "\(base(groupID))/key-requests", nil)
        return (o["requests"] as? [[String: Any]] ?? []).compactMap { ($0["member_id"] as? String)?.lowercased() }
    }

    func clearKeyRequests(_ groupID: String, _ memberIDs: [String]) async throws {
        _ = try await call("DELETE", "\(base(groupID))/key-requests", ["member_ids": memberIDs])
    }

    private func base(_ groupID: String) -> String { "v1/channels/\(groupID)" }

    private func post(_ o: [String: Any]) throws -> ChannelPostDTO {
        guard let dto = ChannelPostDTO(json: o) else { throw GroupFailure.other }
        return dto
    }

    private func call(_ method: String, _ path: String, _ body: [String: Any]?) async throws -> [String: Any] {
        guard let backend = client() else { throw GroupFailure.network }
        let reply: BackendSessionClient.CallsReply
        do { reply = try await backend.callsRequest(method, path, body: body) } catch { throw GroupFailure.network }
        guard (200..<300).contains(reply.status) else { throw GroupFailure(code: reply.object["code"] as? String) }
        return reply.object
    }
}
