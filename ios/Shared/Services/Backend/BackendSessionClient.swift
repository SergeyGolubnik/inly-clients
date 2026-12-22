//
//  BackendSessionClient.swift
//  Inly · Сервер (iPhone)
//
//  Что делает: клиент сервера Inly — регистрация устройства и токен, флаги своего сервера разработчика (`GET /v1/config`),
//  журнал ошибок, удаление данных устройства, общий запрос с одной обработкой 401. 401 обрабатывается в одной точке
//  для всех методов (ERR-0033).
//  Зачем: вход по APP_TOKEN владельца (разработка) или — для всех остальных — по ключу устройства: сервер выдаёт
//  токен на 24 ч за подпись challenge (C-0009, `/v1/auth/*`).
//  Связи: BackendFeatures, BackendEndpoint, BackendErrorCode, ClientError (файл `BackendSessionClient+ClientError`),
//  LogReporter, DeviceIdentity; расширения `BackendSessionClient+…` (сообщения, вложения, контакты, звонки, пуши).
//

import Foundation

/// Клиент сервера Inly.
struct BackendSessionClient {
    /// Адрес сервера.
    let baseURL: URL
    /// Токен приложения владельца; пусто — вход по токену устройства.
    let appToken: String
    /// Сессия URL (подменяется в тестах).
    var urlSession: URLSession = .shared
    /// Идентичность устройства (подменяется в тестах).
    var deviceStore: DeviceIdentity = .shared
    /// Сетевой сбой запроса на этот адрес: каталог серверов переключается на следующий (C-0010).
    var onNetworkFailure: (@Sendable (URL) -> Void)?

    /// Вход по токену устройства (у пользователя нет APP_TOKEN).
    var usesDeviceToken: Bool { appToken.isEmpty }

    #if !os(watchOS)
    // MARK: - Возможности сервера

    /// Флаги из `GET /v1/config` этого сервера без проверки подписи — только для своего сервера разработчика (DEBUG):
    /// адреса из такого конфига не берутся, флаги боевого адреса идут через `ServerDirectory`.
    func features() async throws -> BackendFeatures {
        let object = try await call("GET", BackendEndpoint.config, body: nil, authorized: false)
        guard let text = object["payload"] as? String, let data = ConfigVerifier.base64URL(text),
              let payload = (try? JSONSerialization.jsonObject(with: data)) as? [String: Any] else { throw ClientError.badResponse }
        return BackendFeatures(json: payload)
    }
    #endif

    /// Строки ошибок журнала со сведениями о приложении (`LogReporter`); сервер хранит их 30 дней.
    func postLog(entries: [[String: Any]], app: [String: String]) async throws {
        _ = try await post(BackendEndpoint.log, body: ["entries": entries, "app": app], authorized: true)
    }

    /// Удаляет только действующий аккаунт телефона. Обычный повтор через call может создать новый аккаунт.
    func deleteMyData() async throws {
        guard usesDeviceToken else { throw ClientError.unauthorized }
        let id = try deviceStore.beginDeletion()
        defer { deviceStore.endDeletion() }
        // Даже при наличии токена в Keychain заново доказываем владение именно сохранённым id.
        let token = try await existingToken(deviceID: id)
        guard deviceStore.deviceId == id else { throw ClientError.unauthorized }
        let object = try await perform("POST", BackendEndpoint.delete, body: [:], bearer: token)
        // Только явное подтверждение. JSON-число 1 тоже приводится к Bool, поэтому проверяем тип.
        guard let deleted = object["deleted"] as? NSNumber, CFGetTypeID(deleted) == CFBooleanGetTypeID(),
              deleted.boolValue else { throw ClientError.badResponse }
        try deviceStore.confirmDeletion()
    }

    /// Bearer запроса: APP_TOKEN владельца или токен устройства — с регистрацией устройства, если нужно.
    private func authorization() async throws -> String {
        if !usesDeviceToken { return appToken.trimmingCharacters(in: .whitespacesAndNewlines) }
        if let token = deviceStore.deviceToken { return token }
        return try await register()
    }

    /// Вход по ключу устройства (C-0009): токен доступа на 24 ч.
    /// Один вход на все параллельные запросы: второй ждёт первый и получает тот же токен (ERR-0033).
    @discardableResult
    func register() async throws -> String {
        try await deviceStore.registerOnce { try await performRegistration() }
    }

    /// Токен известного устройства. Никогда не регистрирует новую учётную запись.
    private func existingToken(deviceID: String) async throws -> String {
        let challenge = try await authChallenge()
        let object = try await perform("POST", BackendEndpoint.authToken, body: [
            "device_id": deviceID, "challenge": challenge,
            "signature": try deviceStore.sign(challenge: challenge, subject: deviceID),
        ], bearer: nil)
        guard let token = object["token"] as? String, !token.isEmpty else { throw ClientError.badResponse }
        return token
    }

    /// Вход через DeviceIdentity.registerOnce. После попытки удаления исключаем новую регистрацию даже при 401.
    private func performRegistration() async throws -> String {
        if let deviceId = deviceStore.deviceId {
            do {
                let token = try await existingToken(deviceID: deviceId)
                deviceStore.deviceToken = token
                return token
            } catch ClientError.unauthorized where deviceStore.allowsRegistration {
                deviceStore.deviceId = nil
            }
        }
        guard deviceStore.allowsRegistration else { throw ClientError.unauthorized }
        // Регистрация: открытый ключ и подпись над ним.
        let challenge = try await authChallenge()
        let publicKey = try deviceStore.publicKey()
        let object = try await perform("POST", BackendEndpoint.authRegister, body: [
            "public_key": publicKey, "challenge": challenge, "platform": "ios",
            "signature": try deviceStore.sign(challenge: challenge, subject: publicKey),
        ], bearer: nil)
        guard let token = object["token"] as? String, !token.isEmpty,
              let deviceId = object["device_id"] as? String, !deviceId.isEmpty else { throw ClientError.badResponse }
        deviceStore.deviceId = deviceId
        deviceStore.deviceToken = token
        AppLog.trace(.talk, "backend: устройство зарегистрировано")
        return token
    }

    /// Маршрут входа без токена (восстановление по фразе, C-0050): `POST` с телом JSON, ответ — объект.
    func anonymousPost(_ path: String, body: [String: Any]) async throws -> [String: Any] {
        try await perform("POST", path, body: body, bearer: nil)
    }

    /// Одноразовый challenge сервера.
    private func authChallenge() async throws -> String {
        let object = try await perform("POST", BackendEndpoint.authChallenge, body: [:], bearer: nil)
        guard let challenge = object["challenge"] as? String, !challenge.isEmpty else { throw ClientError.badResponse }
        return challenge
    }

    /// POST через общую обработку 401.
    private func post(_ path: String, body: [String: Any], authorized: Bool) async throws -> [String: Any] {
        try await call("POST", path, body: body, authorized: authorized)
    }

    /// Запрос с единой обработкой 401 для всех методов (ERR-0033): если сервер забыл устройство (удалено, база
    /// сброшена), отвергнутый токен сбрасывается — только он, параллельный запрос мог уже получить новый, —
    /// устройство регистрируется снова (одна регистрация на всех), запрос повторяется один раз. `timeout` — таймаут
    /// запроса.
    func call(_ method: String, _ path: String, body: [String: Any]?, authorized: Bool,
              timeout: TimeInterval = BackendEndpoint.requestTimeoutSeconds) async throws -> [String: Any] {
        // Bearer запроса (nil — запрос без авторизации).
        let bearer = authorized ? try await authorization() : nil
        do {
            return try await perform(method, path, body: body, bearer: bearer, timeout: timeout)
        } catch ClientError.unauthorized where authorized && usesDeviceToken {
            if let bearer { deviceStore.clearToken(ifEqual: bearer) }
            return try await perform(method, path, body: body, bearer: try await authorization(), timeout: timeout)
        }
    }

    /// HTTP-запрос к серверу; ответ — JSON-объект, ошибки — `ClientError`.
    private func perform(_ method: String, _ path: String, body: [String: Any]?, bearer: String?,
                         timeout: TimeInterval = BackendEndpoint.requestTimeoutSeconds) async throws -> [String: Any] {
        // Запрос с таймаутом и заголовками JSON.
        var request = URLRequest(url: baseURL.appendingPathComponent(path))
        request.httpMethod = method
        request.timeoutInterval = timeout
        if let bearer { request.setValue("Bearer \(bearer)", forHTTPHeaderField: "Authorization") }
        request.setValue("application/json", forHTTPHeaderField: "Accept")
        if let body {
            // Непредставимое в JSON тело — ошибка, а не молча пустой запрос (ERR-0033).
            guard JSONSerialization.isValidJSONObject(body) else { throw ClientError.invalidRequest }
            request.setValue("application/json", forHTTPHeaderField: "Content-Type")
            request.httpBody = try JSONSerialization.data(withJSONObject: body)
        }

        // Тело и заголовки ответа.
        let data: Data
        let response: URLResponse
        do {
            (data, response) = try await urlSession.data(for: request)
        } catch {
            let nsError = error as NSError
            if nsError.domain == NSURLErrorDomain, nsError.code == NSURLErrorNotConnectedToInternet {
                throw ClientError.network(L10n.Common.errorNoInternet)
            }
            // Текст системы — в журнал, пользователю — простой (владелец 19.10).
            AppLog.trace(.error, "сервер недоступен: \(error.localizedDescription)")
            onNetworkFailure?(baseURL)
            throw ClientError.network(L10n.Backend.errorUnreachable)
        }
        guard let http = response as? HTTPURLResponse else { throw ClientError.badResponse }
        if http.statusCode == 401 { throw ClientError.unauthorized }  // 403 — «не ваш звонок», не токен (ADR-050)

        // Ответ как JSON-объект (`nil`, если не JSON).
        let object = (try? JSONSerialization.jsonObject(with: data)) as? [String: Any]
        guard (200..<300).contains(http.statusCode) else {
            // Известный `code` — текст приложения; иначе текст сервера; не-JSON тело — общая строка «HTTP N».
            let message = (object?["code"] as? String).flatMap(ClientError.message(forCode:))
                ?? object?["error"] as? String
                ?? ""
            throw ClientError.server(status: http.statusCode, message: message.trimmingCharacters(in: .whitespacesAndNewlines))
        }
        guard let object, path != BackendEndpoint.delete || http.statusCode == 200 else { throw ClientError.badResponse }
        return object
    }
}
