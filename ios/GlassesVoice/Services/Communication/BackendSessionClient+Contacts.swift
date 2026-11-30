//
//  BackendSessionClient+Contacts.swift
//  Inly · Сервисы / Общение
//
//  Что делает: маршруты «Общения» вокруг звонка (backend/API.md «Приглашения», «Контакты и блоки», «Звонки»):
//  приглашение в контакты, состояние ссылки, погашение и отзыв кода, контакты (удаление, блок),
//  «Заблокированные». Отказ сервера — `CallFailure` по стабильному `code`.
//  Зачем: вкладке «Общение» нужен `code` отказа («Приглашение больше не действует», «Не удалось добавить контакт»), как и
//  экрану звонка; общий помощник `callsRequest` уже делает 401 → регистрация и один повтор.
//  Связи: BackendSessionClient+Calls (`callsRequest`), BackendEndpoint, ContactRecord, InviteTicket, LinkInfo,
//  BlockRecord, RecentCall, BackendCommunicationService.
//

import Foundation

/// Приглашения, контакты и блоки через сервер Inly.
extension BackendSessionClient {
    /// Запрос «Общения»: успех — тело ответа, отказ — `CallFailure`.
    private func communicationRequest(_ method: String, _ path: String, body: [String: Any]? = nil) async throws -> [String: Any] {
        let reply = try await callsRequest(method, path, body: body)
        guard (200..<300).contains(reply.status) else { throw reply.failure }
        return reply.object
    }

    /// Код в пути: без пробелов и дефиса, заглавными (сервер сам прощает O/0 и I/L/1).
    private static func pathCode(_ code: String) -> String {
        code.uppercased().filter { $0.isLetter || $0.isNumber }
    }

    /// Новое приглашение в контакты: моё имя для «Как записать?».
    func createInvite(label: String?) async throws -> InviteTicket {
        // Тело приглашения (`invites.request`).
        // «Мой QR» — личная ссылка-визитка (ADR-041): сервер отдаёт действующую или создаёт новую.
        var body: [String: Any] = ["kind": "contact", "reusable": true]
        if let label, !label.isEmpty { body["label"] = label }
        let object = try await communicationRequest("POST", BackendEndpoint.invites, body: body)
        guard let ticket = InviteTicket(json: object) else { throw CallFailure.server(code: "bad_response", status: 201) }
        return ticket
    }

    /// Действующие приглашения (новые сверху): `GET /v1/invites`.
    func listInvites() async throws -> [ActiveInvite] {
        let object = try await communicationRequest("GET", BackendEndpoint.invites)
        let rows = object["invites"] as? [Any] ?? []
        return rows.compactMap { $0 as? [String: Any] }.compactMap(ActiveInvite.init(json:))
    }

    /// Состояние ссылки `/c/<код>` с токеном устройства (звонок: `call_id` для ответа; приглашение: погашено ли).
    func link(code: String) async throws -> LinkInfo {
        // Код без форматирования.
        let clean = Self.pathCode(code)
        let object = try await communicationRequest("GET", "\(BackendEndpoint.links)/\(clean)")
        guard let info = LinkInfo(code: clean, json: object) else { throw CallFailure.server(code: "bad_response", status: 200) }
        return info
    }

    /// Погашение приглашения (QR, ссылка, ручной код): контакт и имя пригласившего для «Как записать?».
    func redeemInvite(code: String) async throws -> (contact: ContactRecord, fromLabel: String?) {
        let object = try await communicationRequest("POST", "\(BackendEndpoint.invites)/\(Self.pathCode(code))/redeem", body: [:])
        guard let contact = ContactRecord(json: object["contact"]) else { throw CallFailure.server(code: "bad_response", status: 200) }
        return (contact, (object["from_label"] as? String).flatMap { $0.isEmpty ? nil : $0 })
    }

    /// Отзыв своего приглашения (QR больше не действует).
    func revokeInvite(code: String) async throws {
        _ = try await communicationRequest("DELETE", "\(BackendEndpoint.invites)/\(Self.pathCode(code))")
    }

    /// Контакты устройства.
    func contacts() async throws -> [ContactRecord] {
        let object = try await communicationRequest("GET", BackendEndpoint.contacts)
        return (object["contacts"] as? [Any] ?? []).compactMap(ContactRecord.init(json:))
    }

    /// «Без звука» (Ф9c): сообщения от собеседника без пуша.
    func setContactMuted(id: String, muted: Bool) async throws -> ContactRecord? {
        let object = try await communicationRequest("PATCH", "\(BackendEndpoint.contacts)/\(id)", body: ["muted": muted])
        return ContactRecord(json: object["contact"])
    }

    /// Удаляет контакт у себя.
    func deleteContact(id: String) async throws {
        _ = try await communicationRequest("DELETE", "\(BackendEndpoint.contacts)/\(id)")
    }

    /// Блокирует или разблокирует контакт.
    func setContactBlocked(id: String, blocked: Bool) async throws {
        _ = try await communicationRequest(blocked ? "POST" : "DELETE", "\(BackendEndpoint.contacts)/\(id)/block", body: blocked ? [:] : nil)
    }

    /// Блокирует гостя по ссылке после звонка (на 24 ч).
    func blockCallPeer(callID: String) async throws {
        _ = try await communicationRequest("POST", "\(BackendEndpoint.calls)/\(callID)/block", body: [:])
    }

    /// «Заблокированные».
    func blocks() async throws -> [BlockRecord] {
        let object = try await communicationRequest("GET", BackendEndpoint.blocks)
        return (object["blocks"] as? [Any] ?? []).compactMap(BlockRecord.init(json:))
    }

    /// Снимает блок по записи «Заблокированных».
    func unblock(id: String) async throws {
        _ = try await communicationRequest("DELETE", "\(BackendEndpoint.blocks)/\(id)")
    }

}
