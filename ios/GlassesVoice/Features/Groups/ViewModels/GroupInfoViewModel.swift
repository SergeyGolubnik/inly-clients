//
//  GroupInfoViewModel.swift
//  Inly · Группы · Модель листа
//
//  Что делает: «Инфо о группе» (C-0051) — название и число участников, «без звука», участники с ролями и меню
//  действий, переименование, добавление моих контактов, ссылка группы и её отзыв, вступление с одобрением, заявки,
//  жалобы; выход из группы и удаление группы.
//  Зачем: права (таблица «Права» protocol/groups.md) решает модель, а вью показывает только разрешённое (ADR-0009);
//  имена участников живут на телефоне (ADR-0034) — метки контактов берутся здесь.
//  Связи: GroupsService, CommunicationService (метки контактов), GroupEntry, GroupMember, GroupRole, GroupFailure;
//  GroupInfoSheet; GroupInfoViewModelTests.
//

import Combine
import Foundation
import Observation

/// Модель листа «Инфо о группе».
@MainActor
@Observable
final class GroupInfoViewModel {
    /// Вопрос перед опасным действием.
    enum Confirmation: Equatable, Identifiable {
        /// Выйти из группы.
        case leave
        /// Удалить группу (владелец).
        case deleteGroup
        /// Передать владение участнику.
        case transfer(memberID: String, name: String)
        /// Удалить участника.
        case remove(memberID: String, name: String)

        /// Идентификатор вопроса.
        var id: String {
            switch self {
            case .leave: return "leave"
            case .deleteGroup: return "deleteGroup"
            case .transfer(let memberID, _): return "transfer-\(memberID)"
            case .remove(let memberID, _): return "remove-\(memberID)"
            }
        }
    }

    /// Пункт меню участника: что можно с ним сделать.
    enum MemberAction: String, Identifiable, Equatable {
        /// Назначить админом (владелец).
        case makeAdmin
        /// Снять админа (владелец).
        case dismissAdmin
        /// Передать владение (владелец).
        case transfer
        /// Удалить участника.
        case remove

        /// Идентификатор пункта.
        var id: String { rawValue }

        /// Подпись пункта меню.
        var title: String {
            switch self {
            case .makeAdmin: return L10n.Groups.roleMakeAdmin
            case .dismissAdmin: return L10n.Groups.roleDismissAdmin
            case .transfer: return L10n.Groups.roleTransfer
            case .remove: return L10n.Groups.memberRemove
            }
        }
    }

    /// Участник для строки списка.
    struct MemberRow: Identifiable, Equatable {
        /// `member_id` участника.
        let id: String
        /// Имя: метка контакта, «Вы» или «Участник».
        let name: String
        /// Подпись роли («Владелец», «Админ»); nil — у участника подписи нет.
        let roleText: String?
        /// Это я.
        let isMe: Bool
        /// Что я могу сделать с участником; пусто — меню нет.
        let actions: [MemberAction]

        /// У строки есть меню действий.
        var hasActions: Bool { !actions.isEmpty }
    }

    /// Заявка на вступление для строки списка.
    struct RequestRow: Identifiable, Equatable {
        /// id заявки.
        let id: String
        /// Имя: метка контакта или «Новый участник».
        let name: String
    }

    /// Жалоба для карточки списка.
    struct ReportRow: Identifiable, Equatable {
        /// id жалобы.
        let id: String
        /// Копия текста или «Не удалось расшифровать».
        let text: String
        /// Причина: «Спам», «Оскорбление», «Другое».
        let reason: String
    }

    /// Мой контакт, которого в группе ещё нет.
    struct Candidate: Identifiable, Equatable {
        /// id контакта.
        let id: String
        /// Имя: метка пользователя или «Контакт Inly».
        let name: String
    }

    /// Сколько символов помещается в название группы.
    static let titleLimit = 64

    /// id группы.
    let groupID: String
    /// Группы.
    private let groups: GroupsService
    /// «Общение»: мои контакты и их метки.
    private let communication: CommunicationService
    /// Куда сообщить, что группы у меня больше нет (лист закрывается).
    private let onLeft: () -> Void

    /// Открыто окно названия группы.
    var showsRename = false
    /// Название в окне переименования.
    var renameTitle = ""
    /// Открыт выбор контактов для добавления.
    var showsAddMembers = false
    /// Выбранные для добавления контакты.
    private(set) var selectedContacts: Set<String> = []
    /// Открытый вопрос перед опасным действием.
    var confirmation: Confirmation?
    /// Текст отказа последнего действия; nil — ошибки нет.
    private(set) var errorText: String?
    /// Идёт операция (кнопки заняты).
    private(set) var isBusy = false
    /// Группа прочитана хотя бы раз.
    private(set) var hasLoaded = false
    /// Я вышел, удалил группу или меня удалили — лист закрывается.
    private(set) var isFinished = false
    /// Ссылка, созданная на этом листе; nil — здесь не создавали.
    private var createdInvite: URL?
    /// Ссылку отозвали на этом листе — серверную из группы не показывать.
    private var inviteRevoked = false
    /// Активная ссылка группы, готовая к «Поделиться»: созданная здесь или с сервера (видна и после повторного входа,
    /// C-0051); nil — ссылки нет.
    var inviteURL: URL? {
        if inviteRevoked { return nil }
        return createdInvite ?? entry?.group.inviteURL.flatMap(URL.init(string:))
    }
    /// Заявки на вступление (владелец и админы).
    private(set) var requestRows: [RequestRow] = []
    /// Открытые жалобы (владелец и админы).
    private(set) var reportRows: [ReportRow] = []
    /// Подписка существует только при открытом листе.
    @ObservationIgnored private var groupUpdates: AnyCancellable?
    /// Поздняя выдача списка не должна затереть решение или вернуть данные после потери прав.
    @ObservationIgnored private var requestsID: UUID?
    /// Расшифровка жалобы сама может перечитать группу при поиске автора. Она не запускает себя повторно.
    @ObservationIgnored private var reportsID: UUID?

    /// Модель над сервисами; без побочных эффектов (загрузка — `load`).
    init(groupID: String, groups: GroupsService, communication: CommunicationService,
         onLeft: @escaping () -> Void) {
        self.groupID = groupID
        self.groups = groups
        self.communication = communication
        self.onLeft = onLeft
    }

    /// Модель над контейнером; nil — группы выключены, листа нет.
    convenience init?(container: AppContainer, groupID: String, onLeft: @escaping () -> Void) {
        guard let groups = container.messages.groups else { return nil }
        self.init(groupID: groupID, groups: groups, communication: container.communication, onLeft: onLeft)
    }

    // MARK: - Состояние

    /// Группа из памяти сервиса (наблюдаемое состояние).
    var entry: GroupEntry? { groups.find(groupID) }

    /// Название группы.
    var title: String { entry?.group.title ?? "" }

    /// Это канал (`kind: channel`).
    var isChannel: Bool { entry?.group.isChannel ?? false }

    /// Заголовок листа: «Инфо о группе» или «Инфо канала».
    var infoTitle: String { isChannel ? L10n.Channels.infoTitle : L10n.Groups.infoTitle }

    /// Участников.
    var memberCount: Int { entry?.group.memberCount ?? 0 }

    /// «N участников» или «N подписчиков».
    var countText: String {
        if let group = entry?.group, group.isChannel { return ChannelViewModel.formatSubscribers(group.subscriberCount) }
        return L10n.Groups.memberCount(memberCount)
    }

    /// Заголовок списка: «Участники» или «Подписчики».
    var membersTitle: String { isChannel ? L10n.Channels.infoSubscribers : L10n.Groups.infoMembers }

    /// Действие выхода: «Выйти из группы» или «Отписаться от канала».
    var leaveTitle: String { isChannel ? L10n.Channels.actionLeave : L10n.Groups.actionLeave }
    /// Строка выхода: у владельца канала её нет — он не подписчик (C-0074).
    var showsLeave: Bool { !(isChannel && isOwner) }

    /// Действие удаления: «Удалить группу» или «Удалить канал».
    var deleteTitle: String { isChannel ? L10n.Channels.actionDelete : L10n.Groups.actionDelete }

    /// Исчезающие сообщения — только у группы, у канала их нет.
    var showsDisappear: Bool { !isChannel }

    /// Пояснение о ключе канала; у группы — nil.
    var keyNoteText: String? { isChannel ? L10n.Channels.infoKeyNote : nil }

    /// Моя роль; группы нет — участник (прав нет).
    var myRole: GroupRole { entry?.group.myRole ?? .member }

    /// Владелец группы.
    var isOwner: Bool { myRole == .owner }

    /// Я владелец или админ: состав, название, ссылка, заявки и жалобы.
    var canManage: Bool { myRole.canManage }

    /// «Без звука» для меня.
    var isMuted: Bool { entry?.group.muted ?? false }

    /// Вступление по ссылке — с одобрением.
    var joinApproval: Bool { entry?.group.joinApproval ?? false }

    /// Таймер исчезающих сообщений группы (`disappear_s`, C-0068), секунды; `0` — выключен.
    var disappearTimer: Int { entry?.group.disappearTimer ?? 0 }

    /// Открыт лист выбора срока исчезающих.
    var showsDisappearSheet = false

    /// Группы у меня больше нет (прочитали и не нашли).
    var isMissing: Bool { hasLoaded && entry == nil }

    /// Участники строками: имя по метке, роли и действия по правам.
    var memberRows: [MemberRow] {
        guard let entry else { return [] }
        return entry.members.map { member in
            MemberRow(id: member.memberID, name: name(for: member), roleText: roleText(member.role),
                      isMe: member.me, actions: actions(for: member))
        }
    }

    /// Мои контакты, которых в группе ещё нет (без удалённых и заблокированных).
    var candidates: [Candidate] {
        guard let entry else { return [] }
        // Контакты, уже состоящие в группе.
        let known = Set(entry.members.compactMap(\.contactID))
        return communication.contacts.filter { !$0.deleted && !$0.blocked && !known.contains($0.id) }
            .map { Candidate(id: $0.id, name: communication.store.label(for: $0.id) ?? L10n.Communication.contactUnnamed) }
    }

    /// «Добавить участников» доступна: выбран хотя бы один контакт.
    var canAddMembers: Bool { !selectedContacts.isEmpty && !isBusy }

    /// «Переименовать» доступна: название 1–64 символа и отличается от текущего.
    var canRename: Bool {
        // Название без пробелов по краям.
        let trimmed = renameTitle.trimmingCharacters(in: .whitespacesAndNewlines)
        return !trimmed.isEmpty && trimmed.count <= Self.titleLimit && trimmed != title
    }

    /// Заголовок открытого вопроса.
    var confirmationTitle: String {
        switch confirmation {
        case .leave: return isChannel ? L10n.Channels.confirmLeaveTitle : L10n.Groups.confirmLeaveTitle
        case .deleteGroup: return isChannel ? L10n.Channels.confirmDeleteTitle : L10n.Groups.confirmDeleteTitle
        case .transfer: return L10n.Groups.confirmTransferTitle
        case .remove: return L10n.Groups.confirmRemoveTitle
        case nil: return ""
        }
    }

    /// Пояснение открытого вопроса.
    var confirmationMessage: String {
        switch confirmation {
        case .leave: return isChannel ? L10n.Channels.confirmLeaveMessage : L10n.Groups.confirmLeaveMessage
        case .deleteGroup: return isChannel ? L10n.Channels.confirmDeleteMessage : L10n.Groups.confirmDeleteMessage
        case .transfer: return L10n.Groups.confirmTransferMessage
        case .remove: return L10n.Groups.confirmRemoveMessage
        case nil: return ""
        }
    }

    /// Подпись подтверждающей кнопки вопроса.
    var confirmationAction: String {
        switch confirmation {
        case .leave: return leaveTitle
        case .deleteGroup: return deleteTitle
        case .transfer: return L10n.Groups.roleTransfer
        case .remove: return L10n.Groups.memberRemove
        case nil: return L10n.Common.actionDelete
        }
    }

    // MARK: - Загрузка

    /// Появление листа: перечитать группу, затем заявки и жалобы (если я админ).
    func load() async {
        stopObserving()
        try? await groups.refresh(groupID)
        guard !Task.isCancelled else { return }
        hasLoaded = true
        groupUpdates = groups.observeRefresh(groupID) { [weak self] in
            self?.groupRefreshed()
        }
        await reloadModeration()
    }

    /// Закрытие листа отменяет наблюдение и применение ещё не полученных ответов.
    func stopObserving() {
        groupUpdates = nil
        requestsID = nil
        reportsID = nil
    }

    /// Кадр заявки не меняет ни состав, ни роль. Список обновляем и при одинаковом снимке группы.
    private func groupRefreshed() {
        guard let id = beginModeration() else { return }
        Task { [weak self] in
            guard let self, requestsID == id else { return }
            await reloadRequests(id)
            if requestsID == id, reportsID == nil { await reloadReports() }
        }
    }

    /// Новый снимок замещает старый. При потере прав скрываем данные до следующей выдачи роли.
    private func beginModeration() -> UUID? {
        guard canManage else {
            requestsID = nil
            reportsID = nil
            requestRows = []
            reportRows = []
            return nil
        }
        let id = UUID()
        requestsID = id
        return id
    }

    /// Перечитать заявки и жалобы: только владельцу и админам.
    private func reloadModeration() async {
        guard groupUpdates != nil, let id = beginModeration() else { return }
        await reloadRequests(id)
        if requestsID == id { await reloadReports() }
    }

    /// В списке остаётся ответ последнего запроса с действующими правами.
    private func reloadRequests(_ id: UUID) async {
        let requests = (try? await groups.requests(groupID)) ?? []
        guard requestsID == id, canManage else { return }
        requestRows = requests.map { request in
            RequestRow(id: request.id, name: request.contactID.flatMap { communication.store.label(for: $0) }
                       ?? L10n.Groups.requestUnknown)
        }
    }

    /// Первый показ или явное действие с жалобами.
    private func reloadReports() async {
        guard groupUpdates != nil, canManage else { return }
        let id = UUID()
        reportsID = id
        let reports = (try? await groups.reports(groupID)) ?? []
        guard reportsID == id, canManage else { return }
        reportRows = reports.map { report in
            ReportRow(id: report.id, text: report.text ?? L10n.Groups.reportUnreadable,
                      reason: Self.reasonText(report.reason))
        }
    }

    // MARK: - Действия

    /// «Без звука» / «Со звуком».
    func setMuted(_ muted: Bool) async {
        await perform { try await groups.setMuted(groupID, muted) }
    }

    /// «Вступление с одобрением».
    func setJoinApproval(_ approval: Bool) async {
        await perform { try await groups.setJoinApproval(groupID, approval) }
    }

    /// Таймер исчезающих группы (C-0068): тот же срок — ничего; иначе `PATCH` с `disappear_s`, отказ — `errorText`.
    /// Меняют только владелец и админ (поле проверяет и сервер).
    func pickDisappear(_ seconds: Int) async {
        guard canManage, seconds != disappearTimer else { return }
        await perform { try await groups.setDisappear(groupID, seconds: seconds) }
    }

    /// «Переименовать»: окно с полем названия.
    func beginRename() {
        renameTitle = title
        showsRename = true
    }

    /// «Сохранить» название группы.
    func rename() async {
        guard canRename else { return }
        await perform { try await groups.rename(groupID, title: renameTitle.trimmingCharacters(in: .whitespacesAndNewlines)) }
        if errorText == nil { showsRename = false }
    }

    /// «Ссылка на группу»: новая ссылка на сервере (прежняя гаснет).
    func createInvite() async {
        guard inviteURL == nil else { return }
        await perform {
            createdInvite = URL(string: try await groups.createInvite(groupID))
            inviteRevoked = false
        }
    }

    /// «Отозвать ссылку».
    func revokeInvite() async {
        await perform {
            try await groups.revokeInvite(groupID)
            createdInvite = nil
            inviteRevoked = true
        }
    }

    /// Отметить контакт для добавления или снять отметку.
    func toggle(_ contactID: String) {
        if selectedContacts.contains(contactID) { selectedContacts.remove(contactID) } else { selectedContacts.insert(contactID) }
    }

    /// Контакт отмечен.
    func isSelected(_ contactID: String) -> Bool { selectedContacts.contains(contactID) }

    /// «Добавить» выбранных контактов; лист закрывается только при успехе.
    func addMembers() async {
        guard canAddMembers else { return }
        await perform {
            try await groups.addMembers(groupID, contactIDs: candidates.map(\.id).filter(selectedContacts.contains))
            selectedContacts = []
            showsAddMembers = false
        }
    }

    /// «Принять» / «Отклонить» заявку.
    func decide(_ requestID: String, approve: Bool) async {
        guard canManage else { return }
        await perform { try await groups.decide(groupID, requestID: requestID, approve: approve) }
        await reloadModeration()
    }

    /// Разобрать жалобу: `delete` — удалить сообщение, `remove` — удалить участника, `dismiss` — отклонить.
    func resolve(_ reportID: String, action: String) async {
        guard canManage else { return }
        await perform { try await groups.resolve(groupID, reportID: reportID, action: action) }
        await reloadModeration()
    }

    /// Пункты меню участника по моей роли и его роли.
    func actions(for member: GroupMember) -> [MemberAction] {
        guard canManage, !member.me else { return [] }
        switch (myRole, member.role) {
        case (.owner, .member), (.owner, .subscriber): return [.makeAdmin, .transfer, .remove]
        case (.owner, .admin): return [.dismissAdmin, .transfer, .remove]
        case (.admin, .member), (.admin, .subscriber): return [.remove]
        default: return []
        }
    }

    /// Пункт меню участника: роль меняется сразу, удаление и передача — после вопроса.
    func choose(_ action: MemberAction, member row: MemberRow) async {
        switch action {
        case .makeAdmin: await setRole(.admin, memberID: row.id)
        case .dismissAdmin: await setRole(.member, memberID: row.id)
        case .transfer: confirmation = .transfer(memberID: row.id, name: row.name)
        case .remove: confirmation = .remove(memberID: row.id, name: row.name)
        }
    }

    /// Вопрос перед выходом из группы.
    func askLeave() {
        confirmation = .leave
    }

    /// Вопрос перед удалением группы (владелец).
    func askDeleteGroup() {
        confirmation = .deleteGroup
    }

    /// Подтвердить вопрос `asked` (снят с экрана до закрытия диалога), иначе открытый.
    /// Диалог SwiftUI обнуляет `confirmation` раньше, чем выполнится задача кнопки (ERR-0097).
    func confirm(_ asked: Confirmation? = nil) async {
        guard let decision = asked ?? confirmation else { return }
        confirmation = nil
        switch decision {
        case .leave: await leave()
        case .deleteGroup: await deleteGroup()
        case .transfer(let memberID, _): await setRole(.owner, memberID: memberID)
        case .remove(let memberID, _): await removeMember(memberID)
        }
    }

    /// «Выйти из группы»: владельцу сервер отвечает «сначала передайте владение».
    func leave() async {
        isBusy = true
        defer { isBusy = false }
        do {
            try await groups.leave(groupID)
            errorText = nil
            finish()
        } catch GroupFailure.ownerMustTransfer {
            errorText = L10n.Groups.errorOwnerMustTransfer
        } catch {
            errorText = Self.failureText(error)
        }
    }

    /// «Удалить группу» (владелец).
    func deleteGroup() async {
        guard isOwner else { return }
        await perform { try await groups.delete(groupID) }
        if errorText == nil { finish() }
    }

    // MARK: - Внутреннее

    /// Имя участника: «Вы», метка моего контакта или «Участник».
    private func name(for member: GroupMember) -> String {
        if member.me { return L10n.Groups.memberMe }
        if let contactID = member.contactID, let label = communication.store.label(for: contactID) { return label }
        // Канал: автор без имени — «Автор», подписчик — «Подписчик».
        if isChannel { return member.role == .subscriber ? L10n.Channels.memberUnknown : L10n.Channels.postAuthor }
        return L10n.Groups.memberUnknown
    }

    /// Подпись роли; у участника подписи нет, у подписчика канала — «Подписчик».
    private func roleText(_ role: GroupRole) -> String? {
        switch role {
        case .owner: return L10n.Groups.roleOwner
        case .admin: return L10n.Groups.roleAdmin
        case .subscriber: return isChannel ? L10n.Channels.roleSubscriber : nil
        case .member: return nil
        }
    }

    /// Причина жалобы по коду сервера.
    private static func reasonText(_ reason: String) -> String {
        switch reason {
        case "spam": return L10n.Groups.reasonSpam
        case "abuse": return L10n.Groups.reasonAbuse
        default: return L10n.Groups.reasonOther
        }
    }

    /// Сменить роль участника (передача владения — тоже смена роли).
    private func setRole(_ role: GroupRole, memberID: String) async {
        await perform { try await groups.setRole(groupID, memberID: memberID, role) }
    }

    /// Удалить участника.
    private func removeMember(_ memberID: String) async {
        await perform { try await groups.removeMember(groupID, memberID: memberID) }
    }

    /// Группы у меня больше нет: закрыть лист и сказать об этом вкладке.
    private func finish() {
        isFinished = true
        onLeft()
    }

    /// Действие с сервером: ошибка — в `errorText`, текст по причине отказа.
    private func perform(_ action: () async throws -> Void) async {
        guard !isBusy else { return }
        isBusy = true
        defer { isBusy = false }
        do {
            try await action()
            errorText = nil
        } catch {
            errorText = Self.failureText(error)
        }
    }

    /// Текст отказа: свои у «нет прав», «не участник» и «сначала передайте владение», иначе общий.
    static func failureText(_ error: Error) -> String {
        switch error as? GroupFailure {
        case .notFound?: return L10n.Groups.errorNotFound
        case .forbidden?: return L10n.Groups.errorForbidden
        case .ownerMustTransfer?: return L10n.Groups.errorOwnerMustTransfer
        default: return GroupFailure.text(error)
        }
    }
}
