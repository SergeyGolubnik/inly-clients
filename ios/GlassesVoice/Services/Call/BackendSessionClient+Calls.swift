//
//  BackendSessionClient+Calls.swift
//  Inly · Сервисы / Звонки
//
//  Что делает: маршруты звонков сервера Inly (backend/API.md «Общение»): создать звонок, ответить, отклонить,
//  положить; отказ сервера — `CallFailure` по стабильному `code` (с `retry_after_s`).
//  Зачем: общий `call()` клиента отдаёт только текст ошибки, а экрану звонка нужен `code` (лист «Баланс» на
//  `balance_low`, «Сейчас много звонков» с паузой); 401 — повторная регистрация и один повтор, как у `call()`.
//  Связи: BackendSessionClient, BackendEndpoint, CallRequest, CallTicket, CallFailure, BackendCallService.
//

import Foundation

/// Звонки через сервер Inly.
extension BackendSessionClient {
    /// Ответ маршрута звонков: статус и тело (в том числе отказ).
    struct CallsReply {
        /// HTTP-статус.
        let status: Int
        /// JSON-тело (пустое, если не JSON).
        let object: [String: Any]
        /// Тело как есть (картинка фото профиля).
        var data = Data()

        /// Отказ сервера как `CallFailure` (для статуса не 2xx).
        var failure: CallFailure {
            CallFailure.from(status: status, code: object["code"] as? String, retryAfter: (object["retry_after_s"] as? NSNumber)?.intValue)
        }
    }

    /// Токен устройства для подпротокола реле (с регистрацией, если её ещё не было).
    func deviceTokenForRelay() async throws -> String {
        if let token = deviceStore.deviceToken { return token }
        return try await register()
    }

    /// Создаёт звонок; отказ — `CallFailure`. Ответ 2xx без билета (тело потерялось) или обрыв сети — один повтор тем же
    /// `client_id`: сервер вернёт уже созданный звонок, и он не останется «сиротой», занимающей устройство до конца ожидания
    /// (приёмка TF-3, 13.10: следующий звонок получал «Сейчас разговаривает»).
    func createCall(_ request: CallRequest) async throws -> CallTicket {
        // Первая попытка: nil — 2xx без разборного билета.
        let first: CallTicket?
        do {
            first = try await createCallOnce(request)
        } catch let failure as CallFailure {
            guard case .network = failure else { throw failure }
            first = nil
        }
        if let first { return first }
        // Повтор тем же запросом (тот же client_id).
        guard let ticket = try await createCallOnce(request) else { throw CallFailure.server(code: "bad_response", status: 200) }
        return ticket
    }

    /// Одна попытка POST /v1/calls: билет; nil — ответ 2xx, из которого билет не разобрать; не 2xx — `CallFailure`.
    private func createCallOnce(_ request: CallRequest) async throws -> CallTicket? {
        let reply = try await callsRequest("POST", BackendEndpoint.calls, body: request.body)
        guard (200..<300).contains(reply.status) else { throw reply.failure }
        return CallTicket(json: reply.object)
    }

    /// Намерение по звонку: `answer` | `decline` | `hangup` | `cancel`. Ответ на звонок возвращает билет с адресом реле.
    @discardableResult
    func callAction(_ action: String, callID: String) async throws -> [String: Any] {
        let reply = try await callsRequest("POST", "\(BackendEndpoint.calls)/\(callID)/\(action)", body: [:])
        guard (200..<300).contains(reply.status) else { throw reply.failure }
        return reply.object
    }

    /// Состояние звонка (`GET /v1/calls/:id`): входящий ещё звонит или звонящий передумал (фаза 5).
    func callState(callID: String) async throws -> CallServerState {
        let reply = try await callsRequest("GET", "\(BackendEndpoint.calls)/\(callID)", body: nil)
        guard (200..<300).contains(reply.status) else { throw reply.failure }
        return CallServerState(json: reply.object)
    }

    /// ICE-серверы видео звонка (`GET /v1/calls/:id/ice_servers`): STUN, TURN Cloudflare и coturn, таймаут ICE.
    func iceServers(callID: String) async throws -> VideoIceConfig {
        let reply = try await callsRequest("GET", "\(BackendEndpoint.calls)/\(callID)/ice_servers", body: nil)
        guard (200..<300).contains(reply.status) else { throw reply.failure }
        return VideoIceConfig(json: reply.object)
    }

    /// Запрос к маршруту звонков с токеном устройства; 401 — регистрация заново и один повтор.
    func callsRequest(_ method: String, _ path: String, body: [String: Any]?) async throws -> CallsReply {
        // Токен этой попытки.
        let token = try await deviceTokenForRelay()
        let first = try await rawRequest(method, path, body: body, bearer: token)
        guard first.status == 401 else { return first }
        deviceStore.clearToken(ifEqual: token)
        return try await rawRequest(method, path, body: body, bearer: try await deviceTokenForRelay())
    }

    /// Адрес запроса: путь и строка запроса после «?» (лента сообщений `?since=`; `appendingPathComponent` закодировал бы
    /// «?» в «%3F», 2.0-B).
    static func requestURL(base: URL, path: String) -> URL {
        // Путь и строка запроса.
        let parts = path.split(separator: "?", maxSplits: 1).map(String.init)
        let url = base.appendingPathComponent(parts.first ?? path)
        guard parts.count == 2, var components = URLComponents(url: url, resolvingAgainstBaseURL: false) else { return url }
        components.percentEncodedQuery = parts[1]
        return components.url ?? url
    }

    /// HTTP-запрос без разбора ошибок: статус и JSON-тело.
    private func rawRequest(_ method: String, _ path: String, body: [String: Any]?, bearer: String) async throws -> CallsReply {
        // Запрос с JSON и токеном.
        var request = URLRequest(url: Self.requestURL(base: baseURL, path: path))
        request.httpMethod = method
        // Подтверждение права передачи действует только по свежему ответу Inly.
        if path.hasSuffix("/calls/active") { request.cachePolicy = .reloadIgnoringLocalCacheData }
        request.timeoutInterval = BackendEndpoint.requestTimeoutSeconds
        request.setValue("Bearer \(bearer)", forHTTPHeaderField: "Authorization")
        request.setValue("application/json", forHTTPHeaderField: "Accept")
        if let body {
            guard JSONSerialization.isValidJSONObject(body) else { throw CallFailure.server(code: "invalid_request", status: 0) }
            request.setValue("application/json", forHTTPHeaderField: "Content-Type")
            request.httpBody = try JSONSerialization.data(withJSONObject: body)
        }
        // Ответ сервера.
        let data: Data, response: URLResponse
        do {
            (data, response) = try await urlSession.data(for: request)
        } catch {
            throw CallFailure.network(error.localizedDescription)
        }
        guard let http = response as? HTTPURLResponse else { throw CallFailure.network("no HTTP response") }
        return CallsReply(status: http.statusCode, object: ((try? JSONSerialization.jsonObject(with: data)) as? [String: Any]) ?? [:], data: data)
    }
}
