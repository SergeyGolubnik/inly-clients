//
//  HTTPE2eKeysBackend.swift
//  Inly · Сквозное шифрование · Сервер
//
//  Что делает: ходит в маршруты ключей `/v1/keys*` по HTTP — загрузка ключей, пополнение одноразовых, счёт,
//  связки собеседника и моих других устройств.
//  Зачем: E2eEngine работает с протоколом E2eKeysBackend, а живой сервер — только здесь (C-0049,
//  protocol/e2e.md); ответы разбираются руками, как на Android (HTTPE2eKeysBackend в E2eKeysBackend.kt).
//  Связи: BackendSessionClient.callsRequest; контракт — protocol/openapi.yaml «keys».
//

import Foundation

/// HTTP-реализация.
@MainActor
final class HTTPE2eKeysBackend: E2eKeysBackend {
    /// Клиент сервера Inly; nil — сессии ещё нет.
    private let client: () -> BackendSessionClient?

    /// Запоминает, откуда брать клиент сервера при каждом запросе.
    init(client: @escaping () -> BackendSessionClient?) {
        self.client = client
    }

    /// Общий запрос: сеть и коды сервера — в E2eKeysFailure, `e2e_off` — в E2eKeysFailure.off.
    private func request(_ method: String, _ path: String, _ body: [String: Any]? = nil) async throws -> [String: Any] {
        guard let backend = client() else { throw E2eKeysFailure.failed }
        let reply: BackendSessionClient.CallsReply
        do { reply = try await backend.callsRequest(method, path, body: body) } catch { throw E2eKeysFailure.failed }
        if reply.object["code"] as? String == "e2e_off" { throw E2eKeysFailure.off }
        guard (200..<300).contains(reply.status) else { throw E2eKeysFailure.failed }
        return reply.object
    }

    /// Загружает ключи устройства: `PUT /v1/keys`.
    func putKeys(_ keys: E2eKeysUpload) async throws { _ = try await request("PUT", "v1/keys", keys.json) }

    /// Пополняет запас одноразовых prekey: `POST /v1/keys/prekeys`.
    func addPrekeys(prekeys: [E2ePrekey], kyber: [E2eSignedKey]) async throws {
        _ = try await request("POST", "v1/keys/prekeys", ["prekeys": prekeys.map(\.json), "kyber_prekeys": kyber.map(\.json)])
    }

    /// Сколько одноразовых prekey осталось: `GET /v1/keys/count`.
    func count() async throws -> (prekeys: Int, kyber: Int) {
        let o = try await request("GET", "v1/keys/count")
        return ((o["prekeys"] as? NSNumber)?.intValue ?? 0, (o["kyber_prekeys"] as? NSNumber)?.intValue ?? 0)
    }

    /// Связки устройств собеседника: `GET /v1/keys/contacts/{id}`.
    func contactBundles(contactID: String) async throws -> [E2eBundle] {
        ((try await request("GET", "v1/keys/contacts/\(contactID)"))["bundles"] as? [Any] ?? []).compactMap(E2eBundle.init(json:))
    }

    /// Связки моих других устройств: `GET /v1/keys/self`.
    func selfBundles() async throws -> [E2eBundle] {
        ((try await request("GET", "v1/keys/self"))["bundles"] as? [Any] ?? []).compactMap(E2eBundle.init(json:))
    }

    /// Связки участника группы (C-0051).
    func memberBundles(groupID: String, memberID: String) async throws -> [E2eBundle] {
        ((try await request("GET", "v1/keys/groups/\(groupID)/members/\(memberID)"))["bundles"] as? [Any] ?? [])
            .compactMap(E2eBundle.init(json:))
    }
}
