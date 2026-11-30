//
//  FakeCommunicationBackend.swift
//  Inly · Тесты «Общения»
//
//  Что делает: сервер «Общения» без сети: отдаёт заданные контакты, недавние, блоки, ссылку и итог погашения,
//  записывает вызовы («redeem CODE», «delete id», «block id true»…), может отказать заданным `CallFailure`.
//  Зачем: CommunicationService и модели экранов проверяются без сервера (ADR-0009).
//  Связи: CommunicationBackendProviding, CommunicationServiceTests, CommunicationViewModelTests.
//

import Foundation
@testable import GlassesVoice

/// Фейковый сервер «Общения».
@MainActor
final class FakeCommunicationBackend: CommunicationBackendProviding {
    /// Контакты.
    var contactsList: [ContactRecord] = []
    /// Блоки.
    var blocksList: [BlockRecord] = []
    /// Ссылка по коду.
    var linkInfo: LinkInfo?
    /// Итог погашения.
    var redeemResult: (contact: ContactRecord, fromLabel: String?)?
    /// Действующие приглашения.
    var invitesList: [ActiveInvite] = []
    /// Отказ любого вызова (вместо ответа).
    var failure: CallFailure?
    /// Вызовы по порядку.
    private(set) var calls: [String] = []

    /// Отказ, если задан.
    private func check() throws {
        if let failure { throw failure }
    }

    /// Новое приглашение.
    func createInvite(label: String?) async throws -> InviteTicket {
        calls.append("invite \(label ?? "-")")
        try check()
        return InviteTicket(code: "7K2M9QXA", displayCode: "7K2M-9QXA", url: URL(string: "https://inly.chat/c/7K2M9QXA")!)
    }
    /// Ссылка.
    func link(code: String) async throws -> LinkInfo {
        calls.append("link \(code)")
        try check()
        guard let linkInfo else { throw CallFailure.server(code: "not_found", status: 404) }
        return linkInfo
    }
    /// Погашение.
    func redeemInvite(code: String) async throws -> (contact: ContactRecord, fromLabel: String?) {
        calls.append("redeem \(code)")
        try check()
        guard let redeemResult else { throw CallFailure.server(code: "not_found", status: 404) }
        return redeemResult
    }
    /// Отзыв.
    func revokeInvite(code: String) async throws {
        calls.append("revoke \(code)")
        try check()
    }
    /// Контакты.
    func contacts() async throws -> [ContactRecord] {
        try check()
        return contactsList
    }

    /// Действующие приглашения.
    func listInvites() async throws -> [ActiveInvite] {
        calls.append("invites")
        try check()
        return invitesList
    }

    /// «Без звука».
    func setContactMuted(id: String, muted: Bool) async throws -> ContactRecord? {
        calls.append("muted \(id) \(muted)")
        try check()
        return contactsList.first { $0.id == id }.map { var c = $0; c.muted = muted; return c }
    }

    /// Удаление.
    func deleteContact(id: String) async throws {
        calls.append("delete \(id)")
        try check()
    }
    /// Блок.
    func setContactBlocked(id: String, blocked: Bool) async throws {
        calls.append("block \(id) \(blocked)")
        try check()
    }
    /// Блок гостя.
    func blockCallPeer(callID: String) async throws { calls.append("blockGuest \(callID)") }
    /// Блоки.
    func blocks() async throws -> [BlockRecord] {
        try check()
        return blocksList
    }
    /// Разблокировка.
    func unblock(id: String) async throws { calls.append("unblock \(id)") }
}
