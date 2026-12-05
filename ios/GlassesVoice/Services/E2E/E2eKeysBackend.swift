//
//  E2eKeysBackend.swift
//  Inly · Сквозное шифрование · Сервер
//
//  Что делает: объявляет сервер ключей `/v1/keys*` (protocol/e2e.md) — загрузку открытых ключей, пополнение
//  одноразовых, счёт, связки устройств собеседника и моих других устройств.
//  Зачем: E2eEngine работает с протоколом, тесты — с фейком, живой HTTP — в HTTPE2eKeysBackend (C-0049).
//  Связи: HTTPE2eKeysBackend, E2eKeysUpload, E2ePrekey, E2eSignedKey, E2eBundle, E2eEngine; контракт —
//  protocol/openapi.yaml «keys».
//

import Foundation

/// Ключи сквозного шифрования на сервере.
@MainActor
protocol E2eKeysBackend: AnyObject {
    /// Загружает ключи устройства целиком (`PUT /v1/keys`).
    func putKeys(_ keys: E2eKeysUpload) async throws
    /// Добавляет порции одноразовых prekey (`POST /v1/keys/prekeys`).
    func addPrekeys(prekeys: [E2ePrekey], kyber: [E2eSignedKey]) async throws
    /// Сколько одноразовых prekey осталось у устройства.
    func count() async throws -> (prekeys: Int, kyber: Int)
    /// Связки устройств собеседника — по ним движок заводит сеансы.
    func contactBundles(contactID: String) async throws -> [E2eBundle]
    /// Связки моих других устройств — им уходит копия конверта.
    func selfBundles() async throws -> [E2eBundle]
    /// `GET /v1/keys/groups/{id}/members/{member_id}` — связки участника группы (C-0051).
    func memberBundles(groupID: String, memberID: String) async throws -> [E2eBundle]
}

/// Значения по умолчанию для серверов ключей без групп.
extension E2eKeysBackend {
    /// Без групп (фейки тестов) — связок нет.
    func memberBundles(groupID: String, memberID: String) async throws -> [E2eBundle] { [] }
}
