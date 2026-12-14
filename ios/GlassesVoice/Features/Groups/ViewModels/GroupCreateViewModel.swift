//
//  GroupCreateViewModel.swift
//  Inly · Группы · Модель листа
//
//  Что делает: два шага создания группы (C-0051): выбор моих контактов галочками и название 1–64 символа;
//  «Создать» зовёт `GroupsService.create` и отдаёт id группы вкладке «Общение» (она открывает чат `g:<id>`).
//  Зачем: новой группе не нужны серверные знания во вью (ADR-0009): вью показывает шаг и пересылает намерения.
//  Связи: CommunicationService (контакты и метки), GroupsService, GroupFailure; GroupCreateSheet,
//  CommunicationViewModel.groupCreated; GroupCreateViewModelTests.
//

import Foundation
import Observation

/// Модель листа «Новая группа».
@MainActor
@Observable
final class GroupCreateViewModel {
    /// Шаг листа.
    enum Stage: Equatable {
        /// Кого добавить.
        case contacts
        /// Название группы.
        case name
    }

    /// Мой контакт для выбора.
    struct Candidate: Identifiable, Equatable {
        /// id контакта.
        let id: String
        /// Имя: метка пользователя или «Контакт Inly».
        let name: String
    }

    /// Шаг листа.
    private(set) var stage: Stage = .contacts
    /// Название группы.
    var title = ""
    /// Вместо группы создать канал.
    var isChannel = false
    /// Выбранные контакты.
    private(set) var selected: Set<String> = []
    /// Идёт создание (кнопка занята).
    private(set) var isBusy = false
    /// Текст отказа сервера; nil — ошибки нет.
    private(set) var failure: String?

    /// Мои контакты для выбора: удалённые и заблокированные не показываются, имена — как в списке чатов.
    let candidates: [Candidate]
    /// Группы.
    private let groups: GroupsService
    /// Если сервиса нет, переключатель на канал не показываем.
    private let channels: ChannelService?
    /// Куда отдать id созданной группы.
    private let onCreated: (String) -> Void

    /// Сколько символов помещается в название.
    static let titleLimit = 64

    /// Модель над сервисами; без побочных эффектов (создание — `create`).
    init(communication: CommunicationService, groups: GroupsService, channels: ChannelService? = nil,
         onCreated: @escaping (String) -> Void) {
        self.groups = groups
        self.channels = channels
        self.onCreated = onCreated
        candidates = communication.contacts.filter { !$0.deleted && !$0.blocked }.map { contact in
            Candidate(id: contact.id, name: communication.store.label(for: contact.id) ?? L10n.Communication.contactUnnamed)
        }
    }

    /// Модель над контейнером; nil — группы выключены, листа нет.
    convenience init?(container: AppContainer, onCreated: @escaping (String) -> Void) {
        guard let groups = container.messages.groups else { return nil }
        self.init(communication: container.communication, groups: groups, channels: container.channels, onCreated: onCreated)
    }

    /// Лист может переключиться на создание канала.
    var canCreateChannel: Bool { channels != nil }

    /// Название без пробелов по краям.
    var trimmedTitle: String { title.trimmingCharacters(in: .whitespacesAndNewlines) }

    /// «Создать» доступна: название не пустое и не длиннее `titleLimit`.
    var canCreate: Bool { !trimmedTitle.isEmpty && trimmedTitle.count <= Self.titleLimit }

    /// Контакт выбран.
    func isSelected(_ contactID: String) -> Bool { selected.contains(contactID) }

    /// Выбрать контакт или снять выбор.
    func toggle(_ contactID: String) {
        if selected.contains(contactID) { selected.remove(contactID) } else { selected.insert(contactID) }
    }

    /// «Далее»: к названию группы.
    func next() {
        guard stage == .contacts else { return }
        failure = nil
        stage = .name
    }

    /// «Назад»: к выбору контактов.
    func back() {
        guard stage == .name else { return }
        failure = nil
        stage = .contacts
    }

    /// «Создать»: группа на сервере, затем экран «Общение» открывает её чат; отказ — текстом.
    func create() async {
        guard canCreate, !isBusy else { return }
        isBusy = true
        failure = nil
        defer { isBusy = false }
        do {
            let contactIDs = candidates.map(\.id).filter(selected.contains)
            if isChannel, let channels {
                onCreated(try await channels.createChannel(title: trimmedTitle, contactIDs: contactIDs))
            } else {
                onCreated(try await groups.create(title: trimmedTitle, contactIDs: contactIDs))
            }
        } catch {
            failure = isChannel ? ChannelViewModel.message(for: error) : GroupFailure.text(error)
        }
    }
}

/// Тексты отказов групп для листов (C-0051).
extension GroupFailure {
    /// Короткий текст отказа: свой у 50 участников, связи, ссылки и выключенных групп, иначе общий.
    static func text(_ error: Error) -> String {
        switch error as? GroupFailure {
        case .full?: return L10n.Groups.errorFull
        case .network?: return L10n.Groups.errorNetwork
        case .inviteInvalid?: return L10n.Groups.errorInviteInvalid
        case .unavailable?: return L10n.Groups.errorUnavailable
        default: return L10n.Groups.errorOther
        }
    }
}
