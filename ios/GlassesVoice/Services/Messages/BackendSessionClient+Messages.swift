//
//  BackendSessionClient+Messages.swift
//  Inly · Сервисы / Сообщения
//
//  Что делает: маршруты сообщений сервера Inly (backend/API.md «Сообщения»): отправка, лента, квитанции, изменить,
//  удалить у всех, реакция, жалоба `kind: message`; адрес канала устройства `wss://…/v1/ws`.
//  Отказ — `MessageFailure` по стабильному `code`.
//  Зачем: 2.0-B, Ф9; общий помощник `callsRequest` уже делает 401 → регистрация и один повтор.
//  Связи: BackendSessionClient+Calls (`callsRequest`), BackendEndpoint, OutgoingMessage, SentMessage, MessageFeedPage,
//  DeviceChannelTicket, BackendMessagesService.
//

import Foundation

/// Сообщения через сервер Inly.
extension BackendSessionClient {
    /// Запрос сообщений: успех — тело ответа, отказ — `MessageFailure`.
    private func messagesRequest(_ method: String, _ path: String, body: [String: Any]? = nil) async throws -> [String: Any] {
        let reply = try await callsRequest(method, path, body: body)
        guard (200..<300).contains(reply.status) else {
            if let mismatch = GroupDevicesMismatch(json: reply.object) { throw MessageFailure.groupMismatch(mismatch) }
            throw MessageFailure.from(status: reply.status, code: reply.object["code"] as? String)
        }
        return reply.object
    }

    /// Отправка (фикстуры `messages.request` / `messages.response`).
    func sendMessage(_ message: OutgoingMessage) async throws -> SentMessage {
        let object = try await messagesRequest("POST", BackendEndpoint.messages, body: message.body)
        guard let sent = SentMessage(json: object) else { throw MessageFailure.server(code: "bad_response", status: 201) }
        return sent
    }

    /// Порция ленты после курсора (фикстура `messages.feed`).
    func messageFeed(since: Int, limit: Int) async throws -> MessageFeedPage {
        let object = try await messagesRequest("GET", "\(BackendEndpoint.messages)?since=\(since)&limit=\(limit)")
        // Записи порции.
        let items = (object["messages"] as? [Any] ?? []).compactMap(MessageFeedItem.init(json:))
        return MessageFeedPage(items: items, next: (object["next"] as? NSNumber)?.intValue ?? since, more: object["more"] as? Bool ?? false)
    }

    /// Квитанции «доставлено / прочитано».
    func acknowledgeMessages(ids: [String], read: Bool, cursor: Int?) async throws {
        // Тело квитанции.
        var body: [String: Any] = ["ids": ids, "read": read]
        if let cursor { body["seq"] = cursor }
        _ = try await messagesRequest("POST", BackendEndpoint.messagesAck, body: body)
    }

    /// Изменить своё сообщение.
    func editMessage(id: String, text: String) async throws {
        _ = try await messagesRequest("PATCH", "\(BackendEndpoint.messages)/\(id)", body: ["text": text])
    }

    /// Изменить конвертами (C-0049, protocol/e2e.md).
    func editMessage(id: String, envelopes: [E2eEnvelopeOut]) async throws {
        _ = try await messagesRequest("PATCH", "\(BackendEndpoint.messages)/\(id)", body: ["envelopes": envelopes.map(\.json)])
    }

    /// Просьба переотправить (C-0064): конверт не расшифровался; true — принята.
    func requestMessageRetry(id: String) async throws -> Bool {
        let object = try await messagesRequest("POST", "\(BackendEndpoint.messages)/\(id)/retry", body: [:])
        return object["queued"] as? Bool ?? false
    }

    /// Просьбы переотправить к этому устройству.
    func messageRetries() async throws -> [E2eRetryRequest] {
        let object = try await messagesRequest("GET", "\(BackendEndpoint.messages)/retries")
        return (object["retries"] as? [Any] ?? []).compactMap(E2eRetryRequest.init(json:))
    }

    /// Ответ на просьбу: новые конверты; `skip` — кому переотправить нечем.
    func resealMessage(id: String, envelopes: [E2eEnvelopeOut], skip: [(to: String, deviceNo: UInt32, memberID: String?)]) async throws {
        let body: [String: Any] = ["envelopes": envelopes.map(\.json),
                                   "skip": skip.map { s -> [String: Any] in
                                       var o: [String: Any] = ["to": s.to, "device_no": Int(s.deviceNo)]
                                       if let member = s.memberID { o["member_id"] = member }
                                       return o
                                   }]
        _ = try await messagesRequest("POST", "\(BackendEndpoint.messages)/\(id)/reseal", body: body)
    }

    /// Удалить у всех.
    func deleteMessageForEveryone(id: String) async throws {
        _ = try await messagesRequest("DELETE", "\(BackendEndpoint.messages)/\(id)")
    }

    /// Реакция (nil — снять).
    func reactToMessage(id: String, emoji: String?) async throws {
        _ = try await messagesRequest("POST", "\(BackendEndpoint.messages)/\(id)/reaction", body: ["emoji": emoji ?? NSNull()])
    }

    /// Общий закреп чата.
    func pinMessage(id: String, pinned: Bool) async throws {
        _ = try await messagesRequest("POST", "\(BackendEndpoint.messages)/\(id)/pin", body: ["pinned": pinned])
    }

    /// Перенос отложенного (C-0069); nil — «отправить сейчас»: поле уходит явным `null`.
    func scheduleMessage(id: String, deliverAt: Date?) async throws -> SentMessage {
        let value: Any = deliverAt.map { Int($0.timeIntervalSince1970) } ?? NSNull()
        let object = try await messagesRequest("POST", "\(BackendEndpoint.messages)/\(id)/schedule", body: ["deliver_at": value])
        guard let sent = SentMessage(json: object) else { throw MessageFailure.server(code: "bad_response", status: 200) }
        return sent
    }

    /// Отчёты о прочтении и «был(а) в сети».
    func messagePrivacy() async throws -> MessagePrivacy {
        let object = try await messagesRequest("GET", BackendEndpoint.messagesSettings)
        guard let privacy = MessagePrivacy(json: object) else { throw MessageFailure.server(code: "bad_response", status: 200) }
        return privacy
    }

    /// Меняет присланные настройки конфиденциальности.
    func setMessagePrivacy(readReceipts: Bool?, lastSeen: Bool?) async throws -> MessagePrivacy {
        // Тело: только присланные поля.
        var body: [String: Any] = [:]
        if let readReceipts { body["read_receipts"] = readReceipts }
        if let lastSeen { body["last_seen"] = lastSeen }
        let object = try await messagesRequest("PATCH", BackendEndpoint.messagesSettings, body: body)
        guard let privacy = MessagePrivacy(json: object) else { throw MessageFailure.server(code: "bad_response", status: 200) }
        return privacy
    }

    /// Адрес канала устройства на хосте сервера (`https` → `wss`) и токен.
    func deviceChannelTicket() async throws -> DeviceChannelTicket {
        // Адрес: тот же хост, схема WebSocket.
        guard var components = URLComponents(url: baseURL.appendingPathComponent(BackendEndpoint.deviceChannel), resolvingAgainstBaseURL: false)
        else { throw MessageFailure.notConfigured }
        components.scheme = components.scheme == "http" ? "ws" : "wss"
        guard let url = components.url else { throw MessageFailure.notConfigured }
        return DeviceChannelTicket(url: url, token: try await deviceTokenForRelay())
    }
}
