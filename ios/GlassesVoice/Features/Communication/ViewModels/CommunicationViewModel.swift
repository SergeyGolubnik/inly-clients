//
//  CommunicationViewModel.swift
//  Inly · Общение · Модель экрана
//
//  Что делает: состояние вкладки «Общение» поверх CommunicationService, CallEngine и кошелька: пустое состояние или
//  список (контакты, недавние), карточка «временно недоступно»/ошибки, тихая проверка «мне дозвонятся» (владелец 19.10:
//  проверка связи — сама, без участия пользователя; ручная — в Настройках), открытый лист; намерения — позвонить по
//  ссылке, добавить контакт, открыть контакт, перезвонить,
//  ссылка, открытая снаружи; список чатов «как в WhatsApp» — закреплённые сверху, архив отдельно (Ф9c; действия —
//  CommunicationViewModel+Chats).
//  Зачем: ≤ 3 касания до звонка (план §5 сценарии 1, 2, 5, 7); вью только показывает и пересылает намерения.
//  Связи: CommunicationService, ContactsStore, CallEngine, ServerFeatures, AppNavigation, CommunicationScreen,
//  ContactRowModel, RecentCallRowModel, CommunicationSheet; CommunicationViewModelTests.
//

import Observation
import UIKit

/// Модель вкладки «Общение».
@MainActor
@Observable
final class CommunicationViewModel {
    /// Открытый лист.
    var sheet: CommunicationSheet?
    /// Путь навигации: открытый экран контакта.
    var path: [ContactRoute] = []
    /// Поиск по меткам контактов.
    var searchText = ""
    /// Строка чата, открытая свайпом (одна на список; Ф9c).
    var openSwipeID: String?
    /// Раздел «Архив» раскрыт (Ф9c).
    var showsArchived = false
    /// Чат, который просят удалить (вопрос «Удалить чат с …?»; Ф9c).
    var deleteCandidate: ContactRowModel?
    /// Уведомление над списком (предел закреплённых, сбой действия); nil — нет.
    var chatNotice: String?

    /// Контакты, недавние, блоки.
    let service: CommunicationService
    /// Звонки.
    private let calls: CallEngine
    /// Возможности сервера (выключатель звонков).
    private let features: ServerFeatures
    /// Переходы (ссылка, открытая снаружи).
    private let navigation: AppNavigation
    /// Фото профиля контактов (ставит `init(container:)`; nil — тесты без фото).
    @ObservationIgnored var avatars: AvatarStore?
    /// iOS запретила уведомления Inly (ставит `init(container:)` по `PushService.permission`).
    @ObservationIgnored var notificationsDenied: () -> Bool = { false }
    /// Токен VoIP при включённом CallKit (`PushService.voipToken`); nil — звонки доходят только обычным пушем.
    @ObservationIgnored var callKitToken: () -> String? = { nil }
    /// Поверх приложения открыт онбординг: второй лист iOS не покажет, ссылка ждёт его закрытия (ERR-0018).
    @ObservationIgnored var onboardingShown: () -> Bool = { false }
    /// Убирает лист согласия на уведомления, если он открыт или ждёт показа; true — убран (ссылка покажется позже).
    @ObservationIgnored var deferPushConsent: () -> Bool = { false }
    /// Последний пост канала по id группы (C-0076: канал с новым постом поднимается в списке); nil — не канал.
    @ObservationIgnored var lastPostDate: (String) -> Date? = { _ in nil }
    /// Сообщения (2.0-B): последнее сообщение и непрочитанные в строке чата; nil — без сообщений (тесты 2.0).
    private let messages: MessagesService?
    /// Группы (C-0051); nil — группы выключены (строки групп и «Новая группа» не показываются).
    let groups: GroupsService?
    /// Состав активных комнат для подписи под названием группы.
    private let groupCalls: GroupCallManager?

    /// Сколько недавних показывать на вкладке.
    static let recentLimit = 5

    /// Модель над сервисами; без побочных эффектов (загрузка — `onAppear`).
    init(service: CommunicationService, calls: CallEngine, features: ServerFeatures, navigation: AppNavigation,
         messages: MessagesService? = nil, groups: GroupsService? = nil, groupCalls: GroupCallManager? = nil) {
        self.service = service
        self.calls = calls
        self.features = features
        self.navigation = navigation
        self.messages = messages
        self.groups = groups
        self.groupCalls = groupCalls
    }

    /// Модель над контейнером приложения.
    convenience init(container: AppContainer) {
        self.init(service: container.communication, calls: container.calls, features: container.features,
                  navigation: container.navigation, messages: container.messages, groups: container.messages.groups,
                  groupCalls: container.groupCalls.manager)
        avatars = container.avatars
        lastPostDate = { [weak container] id in container?.channels?.lastPostDate(id) }
        notificationsDenied = { [push = container.push] in push.permission == .denied }
        callKitToken = { [push = container.push] in push.voipToken() }
        onboardingShown = { [onboarding = container.onboarding] in onboarding.present }
        deferPushConsent = { [push = container.push] in
            // Приглашение важнее: согласие спросим в следующий раз (флаг, не показанный поверх листа, иначе висит).
            guard push.present else { return false }
            push.present = false
            return true
        }
    }

    // MARK: - Состояние

    /// Тихая проверка связи (владелец 19.10: «автоматически, без участия, чтобы было максимум комфортно»): как
    /// `reachable` сервера — входящий доходит VoIP-пушем (CallKit) или обычным пушем; предупреждение — только когда iOS
    /// запретила уведомления и VoIP нет, то есть исправить может лишь сам пользователь; nil — всё в порядке.
    var unreachableWarning: String? {
        guard isAvailable, notificationsDenied(), callKitToken() == nil else { return nil }
        return L10n.Communication.readinessUnreachable
    }

    /// Настройки уведомлений Inly в iOS (кнопка предупреждения).
    static let notificationSettingsURL = URL(string: UIApplication.openNotificationSettingsURLString)

    /// Звонки включены на сервере.
    var isAvailable: Bool { features.callsAvailable }

    /// До первой проверки доступность неизвестна (ERR-0358).
    var showsCallsUnavailable: Bool { !features.isAwaitingInitialConfig && !isAvailable }

    /// Ни контактов, ни групп — пустое состояние с двумя кнопками (после первой загрузки).
    var showsEmptyState: Bool {
        service.hasLoaded && service.contacts.isEmpty && (groups?.groups.isEmpty ?? true)
    }

    /// Ждём начальный конфиг или первую загрузку контактов.
    var isLoading: Bool { features.isAwaitingInitialConfig || (service.isLoading && !service.hasLoaded) }

    /// Текст ошибки загрузки (только пока список ни разу не загрузился).
    var loadFailureText: String? {
        guard !service.hasLoaded, service.loadFailure != nil else { return nil }
        return L10n.Communication.loadFailed
    }

    /// Строки списка чатов: последний звонок подписью, закреплённые сверху (свежий закреп выше), дальше свежие события;
    /// архив — отдельно (`archivedRows`); поиск по имени ищет и в архиве.
    var contactRows: [ContactRowModel] {
        // Строки всех чатов.
        let rows = allRows
        // Поиск без пробелов по краям.
        let query = searchText.trimmingCharacters(in: .whitespacesAndNewlines)
        guard query.isEmpty else {
            return rows.filter { $0.title.localizedCaseInsensitiveContains(query) }.sorted(by: Self.byActivity)
        }
        return rows.filter { !$0.archived }.sorted(by: Self.listOrder)
    }

    /// При ошибке загрузки контактов покупки остаются доступны из локального каталога групп.
    var showsSimpleChats: Bool {
        isAvailable && service.store.simpleMode && (service.hasLoaded || groups?.groups.isEmpty == false)
    }

    /// Все, кого можно выбрать. Поиск по обычному списку и активность не сдвигают карточки.
    var simpleCandidates: [ContactRowModel] {
        let eligibleGroups = Set((groups?.groups ?? []).filter { !$0.group.isChannel }.map { $0.group.chatKey })
        return allRows.filter { !$0.archived && ($0.canCall || eligibleGroups.contains($0.id)) }
            .sorted { $0.title.localizedStandardCompare($1.title) == .orderedAscending }
    }

    /// Только актуальные адресаты в порядке выбора.
    var favoriteRows: [ContactRowModel] { favorites(in: simpleCandidates) }

    /// Применяем сохранённый порядок к одному снимку доступных чатов.
    func favorites(in candidates: [ContactRowModel]) -> [ContactRowModel] {
        let byID = Dictionary(candidates.map { ($0.id, $0) }, uniquingKeysWith: { first, _ in first })
        return service.store.favorites.compactMap { byID[$0] }
    }

    /// Не предлагать ещё один вызов во время разговора.
    var canStartFavoriteCall: Bool { isAvailable && !isCallShown && groupCalls?.busy != true }

    /// Кнопка карточки выполняет обычное действие листа набора с выключенной камерой.
    func callFavorite(_ id: String) async {
        guard service.store.simpleMode, canStartFavoriteCall,
              let row = favoriteRows.first(where: { $0.id == id && $0.canCall && !$0.isGroup }) else { return }
        let setup = CallSetupViewModel(target: .contact(id: row.id, name: row.title), calls: calls, store: service.store)
        await setup.start()
    }

    /// Чаты в архиве, свежие сверху; при поиске пусто (найденные — в общем списке).
    var archivedRows: [ContactRowModel] {
        guard searchText.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty else { return [] }
        return allRows.filter(\.archived).sorted(by: Self.byActivity)
    }

    /// Найденные сообщения во всех чатах (C-0045); без запроса — пусто.
    var messageResults: [MessageSearchResult] {
        guard let messages else { return [] }
        // Имена чатов по id.
        let titles = Dictionary(allRows.map { ($0.id, $0.title) }, uniquingKeysWith: { first, _ in first })
        return MessageSearchResult.search(chats: messages.store.archive.chats, query: searchText) { titles[$0] }
    }

    /// Строки всех чатов без порядка, фильтра и архива: контакты и группы (C-0051).
    private var allRows: [ContactRowModel] {
        let contactRows = service.contacts.map { contact in
            ContactRowModel(contact: contact, label: service.store.label(for: contact.id),
                            lastCall: service.recent.first { $0.contactID == contact.id },
                            lastMessage: messages?.store.lastMessage(for: contact.id),
                            unread: messages?.store.unreadCount(for: contact.id) ?? 0,
                            typing: messages?.isTyping(contact.id) ?? false,
                            draft: messages?.store.draft(for: contact.id),
                            pinnedAt: service.store.pinned[contact.id],
                            archived: service.store.archived.contains(contact.id))
            .withAvatar(avatars?.image(for: contact.id, version: contact.avatarVersion))
        }
        // Группы: сообщения лежат под ключом `g:<id>`, закреп и архив — там же, где у контакта.
        let groupRows = (groups?.groups ?? []).map { entry in
            let key = GroupChat.key(entry.group.id)
            return ContactRowModel(group: entry.group,
                                   lastMessage: messages?.store.lastMessage(for: key),
                                   unread: messages?.store.unreadCount(for: key) ?? 0,
                                   typing: messages?.isTyping(key) ?? false,
                                   draft: messages?.store.draft(for: key),
                                   pinnedAt: service.store.pinned[key],
                                   archived: service.store.archived.contains(key),
                                   hasMention: Self.hasMention(in: messages?.store.messages(for: key) ?? [],
                                                               me: entry.group.myMemberID),
                                   lastPostAt: entry.group.isChannel ? lastPostDate(entry.group.id) : nil,
                                   callParticipants: groupCalls?.active[entry.group.id]?.participants.count)
        }
        return contactRows + groupRows
    }

    /// У группы непрочитанное упоминание меня: «@Имя» в тексте или ответ на моё сообщение (C-0052, ADR-072).
    private static func hasMention(in chat: [ChatMessage], me: String) -> Bool {
        chat.contains { message in
            // Только непрочитанное входящее.
            guard message.isUnread else { return false }
            if message.mentions(me) { return true }
            // Ответ на моё: цитата указывает на моё отправленное сообщение этого чата.
            guard let replied = message.replyTo else { return false }
            return chat.contains { $0.outgoing && ($0.id == replied || $0.clientID == replied) }
        }
    }

    /// Порядок списка: закреплённые сверху (свежий закреп выше), остальные — по свежести события.
    static func listOrder(_ a: ContactRowModel, _ b: ContactRowModel) -> Bool {
        switch (a.pinnedAt, b.pinnedAt) {
        case let (first?, second?): return first > second
        case (.some, nil): return true
        case (nil, .some): return false
        case (nil, nil): return byActivity(a, b)
        }
    }

    /// Свежее событие выше.
    static func byActivity(_ a: ContactRowModel, _ b: ContactRowModel) -> Bool {
        (a.lastActivity ?? .distantPast) > (b.lastActivity ?? .distantPast)
    }

    /// Поле поиска нужно (контактов больше, чем помещается на экран без прокрутки).
    var showsSearch: Bool { service.contacts.count > Self.searchThreshold || messages?.store.archive.chats.isEmpty == false }

    /// С какого числа контактов показывать поиск.
    static let searchThreshold = 5

    /// Идёт звонок (листы закрываются — экран звонка под ними).
    var isCallShown: Bool { calls.phase != .idle }

    /// Код ссылки, открытой снаружи (вью следит за ним и зовёт `takePendingLink`).
    var pendingLinkCode: String? { navigation.pendingLinkCode }

    /// Код ссылки группы, открытой снаружи (вью следит за ним и зовёт `takePendingGroupLink`; C-0051).
    var pendingGroupCode: String? { navigation.pendingGroupCode }

    /// Чат из пуша «Новое сообщение» (вью следит за ним и зовёт `takePendingChat`).
    var pendingChatID: String? { navigation.pendingChatID }
    /// Звонок из «Контактов» телефона (вью следит за ним и зовёт `takePendingCall`).
    var pendingCallID: String? { navigation.pendingCallID }

    // MARK: - Намерения

    /// Появление вкладки: ссылка или чат, открытые до появления, и загрузка списка.
    func onAppear() async {
        takePendingLink()
        takePendingGroupLink()
        takePendingChat()
        await service.refresh()
        try? await groups?.refresh()
    }

    /// Обновить список (потянуть вниз, «Повторить») и ленту сообщений.
    func refresh() async {
        await service.refresh()
        await messages?.sync()
        try? await groups?.refresh()
        await refreshKnownCalls()
    }

    /// При возврате к списку сверяем только известные комнаты в доступных группах.
    func refreshKnownCalls() async {
        guard let groups, let groupCalls else { return }
        for id in groupCalls.active.keys {
            guard !Task.isCancelled else { return }
            guard groups.find(id)?.group.kind == .group, groupCalls.active[id] != nil else { continue }
            await groupCalls.refreshActive(groupID: id)
        }
    }

    /// «Позвонить по ссылке».
    func callByLink() {
        sheet = .callSetup(.link)
    }

    /// «Добавить контакт».
    func addContact() {
        sheet = .invite
    }

    /// Касание контакта — экран контакта (push).
    func open(contactID: String) {
        path = [ContactRoute(contactID: contactID)]
    }

    /// «Новая группа»: лист создания (C-0051); группы выключены — ничего.
    func newGroup() {
        guard groups != nil else { return }
        sheet = .groupCreate
    }

    /// Вступление в группу по коду ссылки `/g/<код>`: лист превью (C-0051; чат откроет H-0079).
    func openGroupJoin(code: String) {
        sheet = .groupJoin(code: code)
    }

    /// Группа создана: лист закрывается, открывается чат группы (ключ `g:<id>`).
    func groupCreated(_ groupID: String) {
        sheet = nil
        open(contactID: GroupChat.key(groupID))
    }

    /// Касание найденного сообщения — чат с переходом к нему (C-0045).
    func openMessage(_ result: MessageSearchResult) {
        path = [ContactRoute(contactID: result.contactID, messageID: result.id)]
    }

    /// Чат из пуша: экран контакта поверх списка (листы закрываются).
    func takePendingChat() {
        guard let contactID = navigation.takePendingChatID() else { return }
        sheet = nil
        open(contactID: contactID)
    }

    /// Звонок из «Контактов» / «Недавних» телефона: лист набора контакту (как «Перезвонить»).
    func takePendingCall() {
        guard let contactID = navigation.takePendingCallID() else { return }
        guard let contact = service.contact(id: contactID), !contact.blocked, !contact.deleted else {
            return open(contactID: contactID)
        }
        sheet = .callSetup(.contact(id: contactID,
                                    name: service.store.label(for: contactID) ?? L10n.Communication.contactUnnamed))
    }

    /// Ссылка, открытая снаружи: лист ответа или «Добавить в контакты?».
    func takePendingLink() {
        // Пока открыт онбординг, код остаётся в навигации — вью заберёт его после закрытия (ERR-0018).
        guard !onboardingShown(), navigation.pendingLinkCode != nil else { return }
        // Лист уведомлений уходит; новый лист — после его анимации, иначе iOS его не покажет.
        if deferPushConsent() {
            Task { @MainActor [weak self] in
                try? await Task.sleep(for: .milliseconds(600))
                self?.presentPendingLink()
            }
        } else {
            presentPendingLink()
        }
    }

    /// Лист «Добавить в контакты?» / ответа по коду из навигации.
    private func presentPendingLink() {
        guard let code = navigation.takePendingLinkCode() else { return }
        sheet = .incomingLink(code: code)
    }

    /// Ссылка группы, открытая снаружи: лист вступления по коду `/g/<код>` (C-0051).
    func takePendingGroupLink() {
        // Пока открыт онбординг, второй лист iOS не покажет — код ждёт его закрытия (ERR-0018).
        guard !onboardingShown(), let code = navigation.takePendingGroupCode() else { return }
        openGroupJoin(code: code)
    }

    /// Звонок начался — закрыть листы (набор мог открыться из карточки контакта); экран звонка закрыт — обновить список:
    /// «Недавние» показывают итог звонка, а не «Не ответили» из списка до ответа (приёмка TF-3, 13.10).
    func callShown(_ shown: Bool) {
        if shown { sheet = nil } else { Task { await service.refresh() } }
    }

    /// Закрытие листа: список мог измениться (контакт добавлен, удалён, заблокирован).
    func sheetDismissed() async {
        await service.refresh()
    }
}
