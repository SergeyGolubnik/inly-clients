//
// BackendSessionClient+Transfer.swift
// Inly iOS · Services · Перенос на новый телефон
//
// Что делает: запрос без токена со статусом и телом как есть — опрос `GET /v1/auth/transfer/{nonce}` и claim
// (C-0065): переносу нужны коды 404/409/410, а обычный анонимный запрос отдаёт только текст ошибки.
// Зачем: новый телефон ещё без учётной записи — токена нет.
// Связи: TransferService; соседний `rawRequest` в BackendSessionClient+Calls.swift — с токеном.
//

import Foundation

/// Запросы переноса без токена.
extension BackendSessionClient {
    /// Запрос без токена; nil-ответа нет — сеть бросает `TransferFailure.network`.
    func transferRequest(_ method: String, _ path: String, body: [String: Any]?) async throws -> CallsReply {
        var request = URLRequest(url: Self.requestURL(base: baseURL, path: path))
        request.httpMethod = method
        request.timeoutInterval = BackendEndpoint.requestTimeoutSeconds
        request.setValue("application/json", forHTTPHeaderField: "Accept")
        if let body {
            guard JSONSerialization.isValidJSONObject(body) else { throw TransferFailure.failed }
            request.setValue("application/json", forHTTPHeaderField: "Content-Type")
            request.httpBody = try JSONSerialization.data(withJSONObject: body)
        }
        let data: Data, response: URLResponse
        do {
            (data, response) = try await urlSession.data(for: request)
        } catch {
            throw TransferFailure.network
        }
        guard let http = response as? HTTPURLResponse else { throw TransferFailure.network }
        return CallsReply(status: http.statusCode, object: ((try? JSONSerialization.jsonObject(with: data)) as? [String: Any]) ?? [:], data: data)
    }
}
