//
//  AvatarBackendProviding.swift
//  Inly · Сервисы / Общение
//
//  Что делает: что нужно от сервера для фото профиля — своя версия, поставить, удалить, фото контакта.
//  Зачем: план 2026-10-15-user-avatar (владелец 15.10: фото на сервере, видят контакты и гость по ссылке); AvatarStore
//  не знает про HTTP — боевой сервер, заглушка `-stubBackend` и фейк тестов.
//  Связи: BackendAvatarService, StubAvatarBackend (DEBUG), FakeAvatarBackend (тесты), AvatarStore.
//

import Foundation

/// Сервер фото профиля.
@MainActor
protocol AvatarBackendProviding: AnyObject {
    /// Версия своего фото на сервере; nil — фото нет.
    func myAvatarVersion() async throws -> Int?
    /// Своё фото с сервера (JPEG); nil — фото нет (после переустановки, Ф9c часть 2).
    func myAvatar() async throws -> Data?
    /// Поставить своё фото (JPEG); новая версия.
    func uploadAvatar(_ jpeg: Data) async throws -> Int
    /// Удалить своё фото.
    func deleteAvatar() async throws
    /// Фото контакта (JPEG); nil — фото нет или скрыто.
    func contactAvatar(contactID: String) async throws -> Data?
}
