//
//  BackendCommunicationService.swift
//  Inly · Сервисы / Общение
//
//  Что делает: боевой сервер «Общения» поверх BackendSessionClient; клиент создаётся на каждый запрос (адрес и токен
//  могли смениться в Настройках разработчика).
//  Зачем: CommunicationService видит только протокол CommunicationBackendProviding (фейк в тестах и превью).
//  Связи: CommunicationBackendProviding, BackendSessionClient+Contacts, AppContainer.
//

import Foundation

/// Боевой сервер «Общения».
@MainActor
final class BackendCommunicationService: CommunicationBackendProviding {
    /// Клиент сервера на момент запроса (nil — сервер не настроен).
    private let client: () -> BackendSessionClient?

    /// Сервер «Общения» над фабрикой клиентов.
    init(client: @escaping () -> BackendSessionClient?) {
        self.client = client
    }

    /// Клиент или отказ «не настроено».
    private func backend() throws -> BackendSessionClient {
        guard let backend = client() else { throw CallFailure.notConfigured }
        return backend
    }

    /// Новое приглашение в контакты.
    func createInvite(label: String?) async throws -> InviteTicket {
        try await backend().createInvite(label: label)
    }

    /// Действующие приглашения.
    func listInvites() async throws -> [ActiveInvite] {
        try await backend().listInvites()
    }

    /// Состояние ссылки.
    func link(code: String) async throws -> LinkInfo {
        try await backend().link(code: code)
    }

    /// Погашение приглашения.
    func redeemInvite(code: String) async throws -> (contact: ContactRecord, fromLabel: String?) {
        try await backend().redeemInvite(code: code)
    }

    /// Отзыв приглашения.
    func revokeInvite(code: String) async throws {
        try await backend().revokeInvite(code: code)
    }

    /// Контакты.
    func contacts() async throws -> [ContactRecord] {
        try await backend().contacts()
    }

    /// «Без звука» (Ф9c).
    func setContactMuted(id: String, muted: Bool) async throws -> ContactRecord? {
        try await backend().setContactMuted(id: id, muted: muted)
    }

    /// Удаление контакта.
    func deleteContact(id: String) async throws {
        try await backend().deleteContact(id: id)
    }

    /// Блок контакта.
    func setContactBlocked(id: String, blocked: Bool) async throws {
        try await backend().setContactBlocked(id: id, blocked: blocked)
    }

    /// Блок гостя по ссылке.
    func blockCallPeer(callID: String) async throws {
        try await backend().blockCallPeer(callID: callID)
    }

    /// «Заблокированные».
    func blocks() async throws -> [BlockRecord] {
        try await backend().blocks()
    }

    /// Снять блок.
    func unblock(id: String) async throws {
        try await backend().unblock(id: id)
    }

}
