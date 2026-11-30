//
//  CommunicationBackendProviding.swift
//  Inly · Сервисы / Общение
//
//  Что делает: что вкладке «Общение» нужно от сервера: приглашения, ссылки, контакты, блоки.
//  Зачем: CommunicationService и ViewModel экранов проверяются в тестах с фейком, без сети (ADR-0009).
//  Связи: BackendCommunicationService (боевой), PreviewCommunicationBackend (превью и тесты, DEBUG), CommunicationService.
//

import Foundation

/// Сервер «Общения» (кроме самого звонка — он в `CallBackendProviding`).
@MainActor
protocol CommunicationBackendProviding: AnyObject {
    /// Новое приглашение в контакты.
    func createInvite(label: String?) async throws -> InviteTicket
    /// Действующие приглашения (не отозваны, не истекли, новые сверху).
    func listInvites() async throws -> [ActiveInvite]
    /// Состояние ссылки `/c/<код>`.
    func link(code: String) async throws -> LinkInfo
    /// Погашение приглашения: контакт и имя пригласившего.
    func redeemInvite(code: String) async throws -> (contact: ContactRecord, fromLabel: String?)
    /// Отзыв своего приглашения.
    func revokeInvite(code: String) async throws
    /// Контакты устройства.
    func contacts() async throws -> [ContactRecord]
    /// «Без звука» (Ф9c): сообщения от собеседника без пуша.
    func setContactMuted(id: String, muted: Bool) async throws -> ContactRecord?
    /// Удаление контакта у себя.
    func deleteContact(id: String) async throws
    /// Блок или разблокировка контакта.
    func setContactBlocked(id: String, blocked: Bool) async throws
    /// Блок гостя по ссылке после звонка.
    func blockCallPeer(callID: String) async throws
    /// «Заблокированные».
    func blocks() async throws -> [BlockRecord]
    /// Снять блок по записи.
    func unblock(id: String) async throws
}
