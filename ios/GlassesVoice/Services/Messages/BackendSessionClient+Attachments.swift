//
//  BackendSessionClient+Attachments.swift
//  Inly · Сервисы / Сообщения
//
//  Что делает: вложения на сервере Inly: создать загрузку, отправить часть сырыми байтами, скачать файл, подтвердить
//  «сохранил» (сервер стирает файл). Токен устройства и повтор после 401 — как у остальных маршрутов «Общения».
//  Зачем: Ф9b (контракт — backend/API.md «Вложения»); JSON-клиент звонков не умеет сырое тело и долгие скачивания.
//  Связи: BackendMessagesService, AttachmentUpload, AttachmentSlot, MessageFailure, BackendEndpoint.
//

import Foundation

/// Вложения через сервер Inly.
extension BackendSessionClient {
    /// Таймаут части и скачивания (файл до 25 МБ по сотовой).
    static let attachmentTimeoutSeconds: TimeInterval = 120

    /// Создать загрузку.
    func createAttachment(_ upload: AttachmentUpload) async throws -> AttachmentSlot {
        let reply = try await callsRequest("POST", BackendEndpoint.messageAttachments, body: upload.body)
        guard (200..<300).contains(reply.status) else { throw MessageFailure.from(status: reply.status, code: reply.object["code"] as? String) }
        guard let id = reply.object["id"] as? String, let part = (reply.object["part_bytes"] as? NSNumber)?.intValue, part > 0 else {
            throw MessageFailure.server(code: "bad_response", status: reply.status)
        }
        return AttachmentSlot(id: id.lowercased(), partBytes: part)
    }

    /// Часть `index` (с нуля); true — файл загружен целиком и проверен.
    func uploadAttachmentPart(id: String, index: Int, data: Data) async throws -> Bool {
        let reply = try await bytesRequest("PUT", "\(BackendEndpoint.messageAttachments)/\(id)/parts/\(index)", body: data)
        guard (200..<300).contains(reply.status) else { throw MessageFailure.from(status: reply.status, code: reply.object["code"] as? String) }
        return reply.object["complete"] as? Bool ?? false
    }

    /// Файл вложения.
    func downloadAttachment(id: String) async throws -> Data {
        let reply = try await bytesRequest("GET", "\(BackendEndpoint.messageAttachments)/\(id)", body: nil)
        guard (200..<300).contains(reply.status) else { throw MessageFailure.from(status: reply.status, code: reply.object["code"] as? String) }
        return reply.data
    }

    /// «Сохранил у себя» — сервер стирает файл.
    func confirmAttachment(id: String) async throws {
        let reply = try await callsRequest("DELETE", "\(BackendEndpoint.messageAttachments)/\(id)", body: nil)
        guard (200..<300).contains(reply.status) || reply.status == 404 else {
            throw MessageFailure.from(status: reply.status, code: reply.object["code"] as? String)
        }
    }

    /// Запрос с сырым телом (часть) или сырым ответом (файл); 401 — регистрация заново и один повтор.
    func bytesRequest(_ method: String, _ path: String, body: Data?) async throws -> CallsReply {
        // Токен этой попытки.
        let token = try await deviceTokenForRelay()
        let first = try await bytesOnce(method, path, body: body, bearer: token)
        guard first.status == 401 else { return first }
        deviceStore.clearToken(ifEqual: token)
        return try await bytesOnce(method, path, body: body, bearer: try await deviceTokenForRelay())
    }

    /// Одна попытка: статус, JSON (если есть) и тело как есть.
    private func bytesOnce(_ method: String, _ path: String, body: Data?, bearer: String) async throws -> CallsReply {
        // Запрос с токеном.
        var request = URLRequest(url: Self.requestURL(base: baseURL, path: path))
        request.httpMethod = method
        request.timeoutInterval = Self.attachmentTimeoutSeconds
        request.setValue("Bearer \(bearer)", forHTTPHeaderField: "Authorization")
        if let body {
            request.setValue("application/octet-stream", forHTTPHeaderField: "Content-Type")
            request.httpBody = body
        }
        // Ответ сервера.
        let data: Data, response: URLResponse
        do {
            (data, response) = try await urlSession.data(for: request)
        } catch {
            throw MessageFailure.network(error.localizedDescription)
        }
        guard let http = response as? HTTPURLResponse else { throw MessageFailure.network("no HTTP response") }
        // JSON — только у ответов-объектов (отказы, части).
        let isJSON = (http.value(forHTTPHeaderField: "Content-Type") ?? "").contains("json")
        let object = isJSON ? ((try? JSONSerialization.jsonObject(with: data)) as? [String: Any]) ?? [:] : [:]
        return CallsReply(status: http.statusCode, object: object, data: data)
    }
}
