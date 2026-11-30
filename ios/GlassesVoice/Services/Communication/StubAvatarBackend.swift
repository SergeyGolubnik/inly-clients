//
//  StubAvatarBackend.swift
//  Inly · Сервисы / Общение (DEBUG)
//
//  Что делает: сервер фото без сети для `-stubBackend`: своё фото «принимается» (версия растёт), фото контактов нет.
//  Зачем: демо и UI-тесты не ходят в прод (как StubCommunicationBackend).
//  Связи: AvatarBackendProviding, AppContainer (`-stubBackend`).
//

#if DEBUG
import Foundation

/// Сервер фото без сети (DEBUG).
@MainActor
final class StubAvatarBackend: AvatarBackendProviding {
    /// Версия «на сервере».
    private var version: Int?

    /// Своя версия.
    func myAvatarVersion() async throws -> Int? { version }

    /// Своего фото «на сервере» нет — только версия.
    func myAvatar() async throws -> Data? { nil }
    /// Принять фото — следующая версия.
    func uploadAvatar(_ jpeg: Data) async throws -> Int {
        let next = (version ?? 0) + 1
        version = next
        return next
    }

    /// Удалить.
    func deleteAvatar() async throws { version = nil }

    /// Фото контактов нет.
    func contactAvatar(contactID: String) async throws -> Data? { nil }
}
#endif
