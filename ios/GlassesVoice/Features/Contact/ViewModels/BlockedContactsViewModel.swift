//
//  BlockedContactsViewModel.swift
//  Inly · Контакт · Модель «Заблокированные»
//
//  Что делает: список блоков с сервера — контакты (по метке) и гости по ссылке («Гость по ссылке · дата · блок на
//  24 ч»); «Разблокировать».
//  Зачем: план «Общение» §5 сценарий 8 — разблокировать можно в Настройки → «Общение» → «Заблокированные».
//  Связи: CommunicationService (blocks, unblock), ContactsStore (метки), BlockRecord, BlockedContactsScreen.
//

import Foundation
import Observation

/// Модель экрана «Заблокированные».
@MainActor
@Observable
final class BlockedContactsViewModel {
    /// Строка блока.
    struct Row: Identifiable, Equatable {
        /// Id записи блока.
        let id: String
        /// Имя или «Гость по ссылке».
        let title: String
        /// Подпись (у гостя — дата и «блок на 24 ч»).
        let subtitle: String?
        /// Инициалы (у гостя — пусто).
        let initials: String
    }

    /// Идёт загрузка.
    private(set) var isLoading = false
    /// Ошибка загрузки или разблокировки.
    private(set) var errorText: String?

    /// «Общение».
    private let service: CommunicationService

    /// Модель над сервисом; загрузка — `load`.
    init(service: CommunicationService) {
        self.service = service
    }

    /// Модель над контейнером приложения.
    convenience init(container: AppContainer) {
        self.init(service: container.communication)
    }

    /// Строки блоков.
    var rows: [Row] {
        service.blocks.map { record in
            switch record.kind {
            case .contact:
                // Метка контакта или запасное имя.
                let label = record.contactID.flatMap(service.store.label(for:))
                return Row(id: record.id, title: label ?? L10n.Communication.contactUnnamed, subtitle: nil,
                           initials: label.map(InlyAvatar.initials(of:)) ?? "")
            case .guest:
                // Когда заблокирован.
                let when = record.createdAt?.shortStamp() ?? ""
                return Row(id: record.id, title: L10n.Contact.blockedGuest, subtitle: L10n.Contact.blockedGuestDetail(when), initials: "")
            }
        }
    }

    /// Пусто — «Никто не заблокирован».
    var isEmpty: Bool { !isLoading && service.blocks.isEmpty }

    /// Загружает блоки.
    func load() async {
        isLoading = true
        defer { isLoading = false }
        do {
            try await service.refreshBlocks()
            errorText = nil
        } catch {
            errorText = CommunicationService.failure(error).displayText
        }
    }

    /// «Разблокировать».
    func unblock(_ id: String) async {
        guard let record = service.blocks.first(where: { $0.id == id }) else { return }
        do {
            try await service.unblock(record)
            errorText = nil
        } catch {
            errorText = CommunicationService.failure(error).displayText
        }
    }
}
