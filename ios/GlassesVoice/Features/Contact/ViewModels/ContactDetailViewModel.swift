//
//  ContactDetailViewModel.swift
//  Inly · Контакт · Модель карточки
//
//  Что делает: карточка контакта — имя (метка), «Позвонить» (лист набора), «Переименовать», «Заблокировать»
//  (с подтверждением) / «Разблокировать», «Пожаловаться», «Удалить».
//  Зачем: план «Общение» §5 сценарии 5 и 8; блок живёт на сервере, метка — только здесь.
//  Связи: CommunicationService, ContactsStore, CallSetupSheet (через `callSetup`), ContactNameSheet,
//  ContactDetailSheet.
//

import Foundation
import UIKit
import Observation

/// Модель карточки контакта.
@MainActor
@Observable
final class ContactDetailViewModel {
    /// Id контакта.
    let contactID: String
    /// Лист набора (звонок из карточки).
    var callSetup: CallSetupTarget?
    /// Лист «Переименовать».
    var showsRename = false
    /// Подтверждение блока.
    var showsBlockConfirmation = false
    /// Лист жалобы.
    /// Лист «Медиа и файлы» (Ф9b).
    var showsMedia = false
    /// Подтверждение удаления.
    var showsDeleteConfirmation = false
    /// Контакт удалён — карточка закрывается.
    private(set) var isDeleted = false
    /// Ошибка последнего действия.
    private(set) var errorText: String?
    /// Контакт записан в «Контакты» телефона (C-0018).
    private(set) var isSavedToPhone = false
    /// Системный выбор контакта телефона для «Добавить к существующему» (C-0018).
    var showsPhoneContactPicker = false
    /// Выбор контакта с выдачей доступа (доступ «только выбранные»).
    var showsContactAccessPicker = false
    /// Перечитать имена и фото из телефонной книги после сохранения или снятия связки.
    @ObservationIgnored private var refreshPhoneBook: (() async -> Void)?
    /// Записи Inly в «Контактах» телефона; nil — тесты и превью.
    private var phoneContacts: PhoneContactsStore?

    /// «Общение».
    private let service: CommunicationService

    /// Видеозвонки доступны (сервер и сборка с WebRTC, план 2026-10-17-video-calls).
    private let videoAvailable: () -> Bool

    /// Модель по id контакта.
    init(contactID: String, service: CommunicationService, videoAvailable: @escaping () -> Bool = { false }) {
        self.contactID = contactID
        self.service = service
        self.videoAvailable = videoAvailable
    }

    /// Модель над контейнером приложения.
    convenience init(container: AppContainer, contactID: String) {
        self.init(contactID: contactID, service: container.communication,
                  videoAvailable: { [features = container.features] in VideoSupport.isCompiled && features.videoCallsAvailable })
        avatars = container.avatars
        phoneContacts = container.phoneContacts
        isSavedToPhone = container.phoneContacts.isSaved(contactID: contactID)
        refreshPhoneBook = { [weak container] in await container?.refreshPhoneBook() }
    }

    // MARK: - Контакты телефона (C-0018)

    /// «Сохранить в контакты» → «Новый контакт»; [existingIdentifier] — выбранный в системном выборе контакт.
    func saveToPhone(existingIdentifier: String? = nil) async {
        guard let phoneContacts else { return }
        guard await phoneContacts.requestAccess() else {
            errorText = L10n.Communication.phoneContactsDenied
            return
        }
        do {
            try phoneContacts.save(contactID: contactID, name: name, existingIdentifier: existingIdentifier)
            isSavedToPhone = true
            errorText = nil
            await refreshPhoneBook?()
        } catch {
            // Доступ «только выбранные», а выбранного контакта среди них нет: системный выбор, который заодно
            // открывает к нему доступ (ERR-0033).
            if existingIdentifier != nil, phoneContacts.isLimitedAccess {
                showsContactAccessPicker = true
            } else {
                errorText = L10n.Communication.phoneContactsFailed
            }
        }
    }

    /// «Добавить к существующему»: право на контакты, затем системный выбор контакта.
    func pickPhoneContact() async {
        guard let phoneContacts else { return }
        guard await phoneContacts.requestAccess() else {
            errorText = L10n.Communication.phoneContactsDenied
            return
        }
        showsPhoneContactPicker = true
    }

    /// «Убрать из контактов»: из контакта телефона уходит только ссылка Inly.
    func unlinkPhone() async {
        guard let phoneContacts, await phoneContacts.requestAccess() else { return }
        phoneContacts.remove(contactID: contactID)
        isSavedToPhone = false
        await refreshPhoneBook?()
    }

    /// Контакт с сервера (после удаления — `nil`).
    private var contact: ContactRecord? { service.contact(id: contactID) }

    /// Имя.
    var name: String { service.store.label(for: contactID) ?? L10n.Communication.contactUnnamed }

    /// Метка (для «Переименовать»).
    var label: String { service.store.label(for: contactID) ?? "" }

    /// Инициалы.
    var initials: String { service.store.label(for: contactID).map(InlyAvatar.initials(of:)) ?? "" }

    /// Фото собеседника; nil — инициалы.
    var avatar: UIImage? { avatars?.image(for: contactID, version: service.contact(id: contactID)?.avatarVersion) }

    /// Фото профиля (ставит `init(container:)`; nil — тесты без фото).
    @ObservationIgnored var avatars: AvatarStore?

    /// Строка контакта (подпись «был недавно» / «заблокирован»).
    var subtitle: String? { contact.map { ContactRowModel(contact: $0, label: service.store.label(for: contactID)).subtitle } ?? nil }


    /// Контакт заблокирован.
    var isBlocked: Bool { contact?.blocked ?? false }

    /// Можно позвонить.
    var canCall: Bool { contact.map { !$0.blocked && !$0.deleted } ?? false }

    /// «Позвонить»: лист набора.
    func call() {
        callSetup = .contact(id: contactID, name: name)
    }

    /// «Видеозвонок» в карточке: видео включено сервером и есть в сборке.
    var canVideoCall: Bool { canCall && videoAvailable() }

    /// «Видеозвонок»: тот же лист набора, звонок — с камерой.
    func videoCall() {
        callSetup = .contact(id: contactID, name: name, video: true)
    }

    /// «Переименовать» → «Сохранить».
    func rename(_ name: String) {
        service.store.setLabel(name, for: contactID)
    }

    /// «Заблокировать» (после подтверждения) / «Разблокировать».
    func toggleBlock() async {
        // Новое состояние блока.
        let blocked = !isBlocked
        await perform { try await service.setBlocked(blocked, contactID: contactID) }
    }

    /// Жалоба на контакт.

    /// «Удалить контакт» (после подтверждения).
    func delete() async {
        await perform { try await service.delete(contactID: contactID) }
        if errorText == nil { isDeleted = true }
    }

    /// Действие с сервером: ошибка — в `errorText`.
    private func perform(_ action: () async throws -> Void) async {
        do {
            try await action()
            errorText = nil
        } catch {
            errorText = CommunicationService.failure(error).displayText
        }
    }
}
