//
//  BackendSessionClient+Recovery.swift
//  Inly · Резервная фраза · Сервер
//
//  Что делает: запросы резервной фразы (C-0050, ADR-069, protocol/recovery.md): состояние, включение, выключение
//  (`/v1/account/recovery`) и восстановление учётной записи новым ключом устройства (`POST /v1/auth/recover`).
//  Зачем: на сервер уходят только recovery_id и хэш секрета; секрет — лишь при восстановлении; подпись — новым ключом.
//  Связи: BackendSessionClient (`callsRequest`, `anonymousPost`), DeviceIdentity.recover, RecoveryPhrase; зовёт
//  RecoveryService. Аналог на Android — HttpRecoveryService.kt.
//

import Foundation

/// Резервная фраза на сервере Inly.
extension BackendSessionClient {
    /// Состояние фразы: `GET /v1/account/recovery`.
    func recoveryStatus() async throws -> RecoveryStatus {
        // Ответ сервера.
        let reply = try await callsRequest("GET", BackendEndpoint.accountRecovery, body: nil)
        guard (200..<300).contains(reply.status), let enabled = reply.object["enabled"] as? Bool else { throw RecoveryFailure.failed }
        return RecoveryStatus(enabled: enabled,
                              createdAt: (reply.object["created_at"] as? NSNumber).map { Date(timeIntervalSince1970: $0.doubleValue) },
                              autoCreatedAt: (reply.object["auto_created_at"] as? NSNumber).map { Date(timeIntervalSince1970: $0.doubleValue) })
    }

    /// Включить или заменить фразу `words`: `PUT /v1/account/recovery` — только recovery_id и verifier.
    func enableRecovery(words: [String]) async throws {
        guard case .valid(let entropy) = RecoveryPhrase.check(words) else { throw RecoveryFailure.badPhrase }
        // Ключи фразы.
        let keys = RecoveryPhrase.keys(entropy)
        let reply = try await callsRequest("PUT", BackendEndpoint.accountRecovery,
                                           body: ["recovery_id": keys.recoveryID, "verifier": keys.verifier])
        guard (200..<300).contains(reply.status) else { throw RecoveryFailure.failed }
    }

    /// Выключить фразу: `DELETE /v1/account/recovery`.
    func disableRecovery() async throws {
        // Ответ сервера.
        let reply = try await callsRequest("DELETE", BackendEndpoint.accountRecovery, body: nil)
        guard (200..<300).contains(reply.status) else { throw RecoveryFailure.failed }
    }

    /// Восстановление по верной фразе (энтропия `entropy`): ключ устройства меняется, challenge подписывается новым ключом; id телефона и токен сохраняются.
    func recoverAccount(entropy: Data) async throws {
        // Ключи фразы.
        let keys = RecoveryPhrase.keys(entropy)
        // Учётную запись, которую телефон уже знает, НЕ удаляем: Keychain переживает переустановку, и это может быть та
        // самая, что восстанавливается (ERR-0087). Пустая просто остаётся со старым ключом.
        let store = deviceStore
        let client = self
        do {
            try await store.recover {
                let challenge = try await client.anonymousPost(BackendEndpoint.authChallenge, body: [:])["challenge"] as? String ?? ""
                let publicKey = try store.publicKey()
                let object = try await client.anonymousPost(BackendEndpoint.authRecover, body: [
                    "recovery_id": keys.recoveryID, "recovery_auth": keys.recoveryAuth, "public_key": publicKey,
                    "challenge": challenge, "platform": "ios",
                    "signature": try store.sign(text: "inly-recover-v1\n\(challenge)\n\(publicKey)\n\(keys.recoveryID)"),
                ])
                guard let deviceID = object["device_id"] as? String, !deviceID.isEmpty,
                      let token = object["token"] as? String, !token.isEmpty else { throw RecoveryFailure.failed }
                return (deviceID, token)
            }
        } catch ClientError.unauthorized {
            throw RecoveryFailure.invalid
        } catch ClientError.server(let status, _) where status == 429 {
            throw RecoveryFailure.rateLimited
        } catch let failure as RecoveryFailure {
            throw failure
        } catch {
            throw RecoveryFailure.failed
        }
        AppLog.trace(.talk, "backend: учётная запись восстановлена по фразе")
    }
}
