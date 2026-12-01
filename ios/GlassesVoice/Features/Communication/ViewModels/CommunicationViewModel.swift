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
    /// Сообщения (2.0-B): последнее сообщение и непрочитанные в строке чата; nil — без сообщений (тесты 2.0).
    private let messages: MessagesService?

    /// Сколько недавних показывать на вкладке.
    static let recentLimit = 5

    /// Модель над сервисами; без побочных эффектов (загрузка — `onAppear`).
    init(service: CommunicationService, calls: CallEngine, features: ServerFeatures, navigation: AppNavigation,
         messages: MessagesService? = nil) {
        self.service = service
        self.calls = calls
        self.features = features
        self.navigation = navigation
        self.messages = messages
    }

    /// Модель над контейнером приложения.
    convenience init(container: AppContainer) {
        self.init(service: container.communication, calls: container.calls, features: container.features,
                  navigation: container.navigation, messages: container.messages)
        avatars = container.avatars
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

    /// Ни контактов, ни недавних — пустое состояние с двумя кнопками (после первой загрузки).
    var showsEmptyState: Bool { service.hasLoaded && service.contacts.isEmpty }

    /// Идёт первая загрузка.
    var isLoading: Bool { service.isLoading && !service.hasLoaded }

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

    /// Строки всех чатов без порядка, фильтра и архива.
    private var allRows: [ContactRowModel] {
        service.contacts.map { contact in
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

    /// Чат из пуша «Новое сообщение» (вью следит за ним и зовёт `takePendingChat`).
    var pendingChatID: String? { navigation.pendingChatID }
    /// Звонок из «Контактов» телефона (вью следит за ним и зовёт `takePendingCall`).
    var pendingCallID: String? { navigation.pendingCallID }

    // MARK: - Намерения

    /// Появление вкладки: ссылка или чат, открытые до появления, и загрузка списка.
    func onAppear() async {
        takePendingLink()
        takePendingChat()
        await service.refresh()
    }

    /// Обновить список (потянуть вниз, «Повторить») и ленту сообщений.
    func refresh() async {
        await service.refresh()
        await messages?.sync()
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
