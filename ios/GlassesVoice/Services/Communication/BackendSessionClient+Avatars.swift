//
//  BackendSessionClient+Avatars.swift
//  Inly · Сервисы / Общение
//
//  Что делает: HTTP фото профиля (backend/API.md «Фото профиля»): `GET /v1/profile`, `PUT|DELETE /v1/profile/avatar`
//  (base64 JPEG в JSON), `GET /v1/contacts/:id/avatar` (байты JPEG, 404 — фото нет).
//  Зачем: план 2026-10-15-user-avatar.
//  Связи: BackendSessionClient+Calls (callsRequest, CallsReply.data), BackendAvatarService.
//

import Foundation

/// Фото профиля на сервере.
extension BackendSessionClient {
    /// Версия своего фото.
    func myAvatarVersion() async throws -> Int? {
        let reply = try await callsRequest("GET", BackendEndpoint.profile, body: nil)
        guard (200..<300).contains(reply.status) else { throw reply.failure }
        return (reply.object["avatar_version"] as? NSNumber)?.intValue
    }

    /// Своё фото; 404 — nil.
    func myAvatar() async throws -> Data? {
        let reply = try await callsRequest("GET", BackendEndpoint.profileAvatar, body: nil)
        if reply.status == 404 { return nil }
        guard (200..<300).contains(reply.status) else { throw reply.failure }
        return reply.data.isEmpty ? nil : reply.data
    }

    /// Поставить своё фото.
    func uploadAvatar(_ jpeg: Data) async throws -> Int {
        let reply = try await callsRequest("PUT", BackendEndpoint.profileAvatar, body: ["image": jpeg.base64EncodedString()])
        guard (200..<300).contains(reply.status) else { throw reply.failure }
        guard let version = (reply.object["avatar_version"] as? NSNumber)?.intValue else {
            throw CallFailure.server(code: "bad_response", status: reply.status)
        }
        return version
    }

    /// Удалить своё фото.
    func deleteAvatar() async throws {
        let reply = try await callsRequest("DELETE", BackendEndpoint.profileAvatar, body: nil)
        guard (200..<300).contains(reply.status) else { throw reply.failure }
    }

    /// Фото контакта; 404 — nil.
    func contactAvatar(contactID: String) async throws -> Data? {
        let reply = try await callsRequest("GET", "\(BackendEndpoint.contacts)/\(contactID)/avatar", body: nil)
        if reply.status == 404 { return nil }
        guard (200..<300).contains(reply.status) else { throw reply.failure }
        return reply.data.isEmpty ? nil : reply.data
    }
}
