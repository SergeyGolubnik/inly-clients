//
//  DeviceIdentity.swift
//  Inly · Сервер Inly (iPhone)
//
//  Что делает: идентичность устройства для сервера Inly (C-0009): ключ устройства (`DeviceKey`, Secure Enclave),
//  id устройства и токен доступа (24 ч), выданные сервером; записи — в Keychain (R-07). Вход — один на все
//  параллельные запросы.
//  Зачем: вход по ключу вместо UUID-как-пароля (ADR-013); ключи хранения — только из `StorageKeys`.
//  Связи: BackendSessionClient (вход, 401), DeviceKey, KeychainStore, StorageKeys; тесты BackendSessionClientTests.
//

import CryptoKit
import Foundation

/// Идентичность устройства для сервера: ключ, id устройства и токен доступа. Хранятся в Keychain (R-07).
final class DeviceIdentity: @unchecked Sendable {
    /// Общий экземпляр.
    static let shared = DeviceIdentity(cleanup: { KeychainStore().removeDeletedAccountKeys() })
    /// Замок: к идентичности обращаются из разных потоков.
    private let lock = NSLock()
    /// Ключи хранения идентичности устройства.
    private let keys: Keys
    /// Идущий вход: параллельные запросы ждут его, а не входят сами (под `lock`, ERR-0033).
    private var registration: Task<String, Error>?
    /// Удаление и вход не могут менять одну и ту же идентичность одновременно.
    private var deleting = false
    /// Метка живёт в контейнере установки вместе с историей. Чистая установка начинает с пустого архива.
    private let deletionURL: URL
    /// Состояние запроса до отправки и после подтверждения сервера.
    private var deletion: Deletion?
    /// Очистка ключей транспорта и копии только у живого клиента.
    private let cleanup: () -> Void

    /// Отпечаток позволяет завершить прерванную очистку только для того же устройства.
    private struct Deletion: Codable {
        /// Сам идентификатор остаётся в Keychain.
        let fingerprint: Data
        /// Только HTTP 200 и deleted=true.
        var confirmed: Bool
    }

    /// Ключи хранения идентичности.
    struct Keys {
        /// Запись Keychain с id устройства, выданным сервером.
        var deviceId = StorageKeys.Keychain.deviceId
        /// Запись Keychain с токеном доступа.
        var token = StorageKeys.Keychain.deviceToken
        /// Запись Keychain с ключом устройства.
        var key = StorageKeys.Keychain.deviceKey
    }

    /// Идентичность на ключах `keys` (по умолчанию — боевые; тесты передают свои).
    init(keys: Keys = Keys(), cleanup: @escaping () -> Void = {}) {
        self.keys = keys
        self.cleanup = cleanup
        deletionURL = URL.applicationSupportDirectory.appendingPathComponent(keys.deviceId + ".deletion")
        if let data = try? Data(contentsOf: deletionURL) {
            deletion = try? JSONDecoder().decode(Deletion.self, from: data)
            if deletion?.confirmed == true { clearDeletedIdentity() }
        }
    }

    /// Сервер подтвердил удаление. Пока локальная история здесь, новый профиль к ней не подключаем.
    var accountDeleted: Bool { lock.withLock { deletion?.confirmed == true } }

    /// Синхронная запись ключей не может пересечься с очисткой удалённого аккаунта.
    func withAccountKeys(_ save: () -> Void) {
        lock.withLock {
            if deletion?.confirmed != true { save() }
        }
    }

    /// При потере ответа можно войти по прежнему id и повторить запрос, но нельзя создать другой аккаунт.
    var allowsRegistration: Bool { lock.withLock { deletion == nil } }

    /// Ключ устройства.
    var key: DeviceKey { DeviceKey(account: keys.key) }

    /// Id устройства, выданный сервером; `nil` — устройство ещё не регистрировалось.
    var deviceId: String? {
        get { lock.lock(); defer { lock.unlock() }; return KeychainStore.get(account: keys.deviceId).flatMap { $0.isEmpty ? nil : $0 } }
        set { lock.lock(); defer { lock.unlock() }; KeychainStore.set(newValue ?? "", account: keys.deviceId) }
    }

    /// Токен доступа, выданный сервером; `nil` — его ещё нет.
    var deviceToken: String? {
        get {
            lock.withLock {
                guard !deleting, deletion?.confirmed != true else { return nil }
                return KeychainStore.get(account: keys.token).flatMap { $0.isEmpty ? nil : $0 }
            }
        }
        set { lock.lock(); defer { lock.unlock() }; KeychainStore.set(newValue ?? "", account: keys.token) }
    }

    /// Открытый ключ устройства, base64url без `=`.
    func publicKey() throws -> String {
        Self.base64url(try key.publicKey())
    }

    /// Подпись строки входа `inly-auth-v1\n<challenge>\n<subject>`, base64url без `=`.
    func sign(challenge: String, subject: String) throws -> String {
        Self.base64url(try key.sign(Data("inly-auth-v1\n\(challenge)\n\(subject)".utf8)))
    }

    /// Сбрасывает токен, только если он всё ещё `token` (его отверг сервер): новый токен, который параллельный запрос
    /// уже получил, не теряется (ERR-0033).
    func clearToken(ifEqual token: String) {
        lock.lock(); defer { lock.unlock() }
        if KeychainStore.get(account: keys.token) == token { KeychainStore.set("", account: keys.token) }
    }

    /// Вход «один на всех»: если вход уже идёт, ждёт его результат; если токен уже есть (вход соседнего запроса только
    /// что закончился) — возвращает его; иначе запускает `work`.
    func registerOnce(_ work: @escaping @Sendable () async throws -> String) async throws -> String {
        // Задача входа — идущая или новая.
        let task: Task<String, Error> = try lock.withLock {
            guard !deleting, deletion?.confirmed != true else { throw BackendSessionClient.ClientError.unauthorized }
            if let running = registration { return running }
            // Вход только что закончился в другом запросе — его токен и есть ответ.
            if let token = KeychainStore.get(account: keys.token), !token.isEmpty { return Task { token } }
            let started = Task { try await work() }
            registration = started
            return started
        }
        // Снять отметку о входе, когда он закончился (если это всё ещё он).
        defer {
            lock.withLock { if registration == task { registration = nil } }
        }
        return try await task.value
    }

    /// Подпись произвольной строки входа (восстановление по фразе: `inly-recover-v1\n…`), base64url без `=`.
    func sign(text: String) throws -> String {
        Self.base64url(try key.sign(Data(text.utf8)))
    }

    /// Восстановление по фразе (C-0050): встаёт на место входа «один на всех» (параллельный запрос не зарегистрирует
    /// новый ключ отдельной учётной записью), дождавшись идущего; прежние id и токен забываются, ключ устройства
    /// заменяется новым, `work` отправляет восстановление этим ключом; удачный итог — id телефона и токен — сохраняется.
    func recover(_ work: @escaping @Sendable () async throws -> (deviceID: String, token: String)) async throws {
        // Задача восстановления вместо входа.
        let task: Task<String, Error> = try lock.withLock {
            guard !deleting, deletion == nil else { throw BackendSessionClient.ClientError.unauthorized }
            let previous = registration
            let started = Task { [keys] in
                _ = try? await previous?.value
                KeychainStore.set("", account: keys.token)
                KeychainStore.set("", account: keys.deviceId)
                KeychainStore.set("", account: keys.key)
                let result = try await work()
                KeychainStore.set(result.deviceID, account: keys.deviceId)
                KeychainStore.set(result.token, account: keys.token)
                return result.token
            }
            registration = started
            return started
        }
        defer {
            lock.withLock { if registration == task { registration = nil } }
        }
        // Отмена вызывающего (экран переноса закрыт, C-0065) отменяет и работу восстановления.
        _ = try await withTaskCancellationHandler { try await task.value } onCancel: { task.cancel() }
    }

    /// Учётная запись ушла на новый телефон (C-0065): id, токен и ключ забыты — следующий запрос зарегистрирует
    /// новое пустое устройство.
    func forget() {
        lock.lock(); defer { lock.unlock() }
        KeychainStore.set("", account: keys.token)
        KeychainStore.set("", account: keys.deviceId)
        KeychainStore.set("", account: keys.key)
    }

    /// Перед отправкой сохраняет намерение на диск: даже после аварийного выхода не будет новой регистрации.
    func beginDeletion() throws -> String {
        try lock.withLock {
            guard !deleting, registration == nil, deletion?.confirmed != true,
                  let id = KeychainStore.get(account: keys.deviceId), !id.isEmpty else {
                throw BackendSessionClient.ClientError.unauthorized
            }
            let fingerprint = Data(SHA256.hash(data: Data(id.utf8)))
            guard deletion == nil || deletion?.fingerprint == fingerprint else { throw BackendSessionClient.ClientError.unauthorized }
            try FileManager.default.createDirectory(at: deletionURL.deletingLastPathComponent(), withIntermediateDirectories: true)
            try recordDeletion(Deletion(fingerprint: fingerprint, confirmed: false))
            deleting = true
            return id
        }
    }

    /// Разрешить повтор после ошибки, сохранив запрет на подмену аккаунта.
    func endDeletion() {
        lock.withLock { deleting = false }
    }

    /// Только после подтверждения сервера. При обрыве между записью и очисткой её завершит init.
    func confirmDeletion() throws {
        try lock.withLock {
            guard deleting, var record = deletion else { throw BackendSessionClient.ClientError.invalidRequest }
            record.confirmed = true
            try recordDeletion(record)
            clearDeletedIdentity()
        }
    }

    /// Синхронно фиксирует переход до выхода из критической секции.
    private func recordDeletion(_ record: Deletion) throws {
        try JSONEncoder().encode(record).write(to: deletionURL, options: [.atomic, .completeFileProtectionUntilFirstUserAuthentication])
        deletion = record
    }

    /// Архив содержит уже расшифрованные сообщения. Удаляем только ключи этого аккаунта, его id последним.
    private func clearDeletedIdentity() {
        guard let id = KeychainStore.get(account: keys.deviceId),
              deletion?.fingerprint == Data(SHA256.hash(data: Data(id.utf8))) else { return }
        cleanup()
        KeychainStore.set("", account: keys.token)
        KeychainStore.set("", account: keys.key)
        KeychainStore.set("", account: keys.deviceId)
    }

    /// base64url без `=`.
    static func base64url(_ data: Data) -> String {
        data.base64EncodedString().replacingOccurrences(of: "+", with: "-").replacingOccurrences(of: "/", with: "_")
            .replacingOccurrences(of: "=", with: "")
    }
}
