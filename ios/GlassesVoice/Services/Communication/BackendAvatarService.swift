//
//  BackendAvatarService.swift
//  Inly · Сервисы / Общение
//
//  Что делает: боевой сервер фото профиля поверх BackendSessionClient (клиент — на каждый запрос, как у «Общения»).
//  Зачем: AvatarStore видит только протокол AvatarBackendProviding (план 2026-10-15-user-avatar).
//  Связи: AvatarBackendProviding, BackendSessionClient+Avatars, AppContainer.
//

import Foundation

/// Боевой сервер фото профиля.
@MainActor
final class BackendAvatarService: AvatarBackendProviding {
    /// Клиент сервера на момент запроса (nil — сервер не настроен).
    private let client: () -> BackendSessionClient?

    /// Сервер фото над фабрикой клиентов.
    init(client: @escaping () -> BackendSessionClient?) {
        self.client = client
    }

    /// Клиент или отказ «не настроено».
    private func backend() throws -> BackendSessionClient {
        guard let backend = client() else { throw CallFailure.notConfigured }
        return backend
    }

    /// Версия своего фото.
    func myAvatarVersion() async throws -> Int? { try await backend().myAvatarVersion() }

    /// Своё фото с сервера.
    func myAvatar() async throws -> Data? { try await backend().myAvatar() }
    /// Поставить своё фото.
    func uploadAvatar(_ jpeg: Data) async throws -> Int { try await backend().uploadAvatar(jpeg) }

    /// Удалить своё фото.
    func deleteAvatar() async throws { try await backend().deleteAvatar() }

    /// Фото контакта.
    func contactAvatar(contactID: String) async throws -> Data? { try await backend().contactAvatar(contactID: contactID) }
}
