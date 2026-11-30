//
//  InviteListViewModel.swift
//  Inly · Приглашение · Модель списка
//
//  Что делает: список действующих приглашений в контакты: загрузка при каждом открытии, пустое состояние, ошибка с
//  повтором и отзыв кода после подтверждения (отозванная строка исчезает).
//  Зачем: лишние коды нужно убирать, не дожидаясь 72 часов; сервер отдаёт только живые коды (H-0006).
//  Связи: CommunicationService (`invites`, `revokeInvite`), ActiveInvite, InviteListView, InviteViewModel (`inviteRevoked`).
//

import Foundation
import Observation

/// Модель списка «Мои приглашения».
@MainActor
@Observable
final class InviteListViewModel {
    /// Действующие приглашения (порядок сервера: новые сверху).
    private(set) var items: [ActiveInvite] = []
    /// Идёт загрузка списка.
    private(set) var isLoading = false
    /// Ошибка загрузки или отзыва (текст для экрана).
    private(set) var errorText: String?
    /// Список загружен хотя бы раз (до этого пустого состояния нет).
    private(set) var hasLoaded = false
    /// Код, для которого спросили подтверждение отзыва; `nil` — вопроса нет.
    var confirmRevoke: String?

    /// «Общение».
    private let service: CommunicationService
    /// Журнал.
    @ObservationIgnored private let log = AppLog.shared
    /// Код отозван: лист «Мой QR» создаёт новый приглашение, если отозвали его код.
    @ObservationIgnored var onRevoked: ((String) -> Void)?

    /// Модель над сервисом; `onRevoked` — сообщить листу «Мой QR».
    init(service: CommunicationService, onRevoked: ((String) -> Void)? = nil) {
        self.service = service
        self.onRevoked = onRevoked
    }

    /// Модель над контейнером приложения.
    convenience init(container: AppContainer, onRevoked: ((String) -> Void)? = nil) {
        self.init(service: container.communication, onRevoked: onRevoked)
    }

    /// Пусто: загрузка прошла, ошибки нет, действующих кодов нет.
    var isEmpty: Bool { hasLoaded && items.isEmpty && errorText == nil }

    /// Загрузка при каждом открытии списка.
    func onAppear() async {
        await load()
    }

    /// Загружает действующие приглашения; ошибка — текст и «Повторить» (список не стирается).
    func load() async {
        guard !isLoading else { return }
        isLoading = true
        defer { isLoading = false }
        do {
            items = try await service.invites()
            errorText = nil
            hasLoaded = true
        } catch {
            errorText = CommunicationService.failure(error).displayText
            log.note(.talk, "общение: приглашения не загрузились (\(CommunicationService.failure(error)))")
        }
    }

    /// «Отозвать»: спросить подтверждение (ссылка и QR перестанут работать).
    func askRevoke(_ item: ActiveInvite) {
        confirmRevoke = item.code
    }

    /// От подтверждения отказались — строка остаётся.
    func cancelRevoke() {
        confirmRevoke = nil
    }

    /// Подтвердили отзыв: код гаснет на сервере, строка исчезает; ошибка — текст и строка остаётся.
    func revokeConfirmed() async {
        guard let code = confirmRevoke else { return }
        await revoke(code: code)
    }

    /// Отзыв кода [code] (из диалога подтверждения): строка исчезает; отказ — ошибка, строка остаётся.
    func revoke(code: String) async {
        confirmRevoke = nil
        do {
            try await service.revokeInvite(code: code)
            items.removeAll { $0.code == code }
            errorText = nil
            hasLoaded = true
            onRevoked?(code)
        } catch {
            errorText = CommunicationService.failure(error).displayText
            log.note(.talk, "общение: приглашение не отозвано (\(CommunicationService.failure(error)))")
        }
    }
}
