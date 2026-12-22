//
//  AppNavigation.swift
//  Inly · Оболочка: переходы
//
//  Что делает: переходы по приложению не из его экранов — выбранная вкладка (и её восстановление при запуске), просьба
//  открыть «Настройки», код ссылки «Общения» или группы, которую открыли снаружи; касание пуша ведёт по своей ссылке.
//  Зачем: пуш-уведомления: касание ведёт на вкладку по ссылке, а ссылки на снятые экраны («Помощник», «Баланс» и
//  старые пуши `translator`) открывают «Общение» (ADR-025). «Общение» — первая вкладка, вход по ссылке `/c/<код>` —
//  «Общение».
//  Связи: AppContainer (создаёт, связывает с PushService.onLink), MainTabView (`tab`; «Настройки» — вкладкой с 15.10),
//  CommunicationScreen (`pendingLinkCode`), GlassesVoiceApp (`openLink`), AppTab, PushLink,
//  StorageKeys.Defaults.lastTab / communicationVisited; AppNavigationTests.
//

import Foundation
import Observation

/// Переходы по приложению.
@MainActor
@Observable
final class AppNavigation {
    /// Выбранная вкладка; каждая смена запоминается (`StorageKeys.Defaults.lastTab`).
    var tab: AppTab {
        didSet { remember(tab) }
    }
    /// Код ссылки «Общения», открытой снаружи (Universal Link, `inly://c/<код>`, QR камерой iPhone); вкладка
    /// «Общение» забирает его и показывает экран ответа или «Добавить в контакты?».
    private(set) var pendingLinkCode: String?
    /// Код ссылки группы `/g/<код>`, открытой снаружи (C-0051); вкладка «Общение» забирает его и показывает лист
    /// вступления.
    private(set) var pendingGroupCode: String?
    /// В этом запуске открывали ссылку «Общения»: согласие на уведомления после онбординга не показывается (ERR-0018).
    @ObservationIgnored private(set) var openedLinkThisLaunch = false
    /// Чат, который открыть на вкладке «Общение» (касание пуша «Новое сообщение», 2.0-B); вкладка забирает его.
    private(set) var pendingChatID: String?
    /// Звонок контакту из «Контактов» / «Недавних» телефона (C-0018, INStartCallIntent); вкладка забирает его.
    private(set) var pendingCallID: String?

    /// Открыть «Настройки» — вкладка внизу (15.10; раньше — лист на вкладке «Помощник»).
    func openSettings() {
        tab = .settings
    }
    /// Пользователь хотя бы раз открыл «Общение» (одноразовый баннер на «Помощнике» больше не нужен).
    private(set) var hasVisitedCommunication: Bool

    /// Хранилище последней вкладки; `nil` — не запоминать (тесты).
    @ObservationIgnored private let defaults: UserDefaults?

    /// Переходы; `isExistingInstall` — установка была до 2.0 (принято согласие или пройден онбординг).
    init(defaults: UserDefaults? = nil, isExistingInstall: Bool = true) {
        self.defaults = defaults
        hasVisitedCommunication = defaults?.bool(forKey: StorageKeys.Defaults.communicationVisited) ?? false
        // Запомненная вкладка; первая запись — сразу, иначе новая установка, не сменившая вкладку, при следующем
        // запуске считалась бы прежней (онбординг уже пройден) и открывалась бы на «Помощнике».
        let stored = defaults?.string(forKey: StorageKeys.Defaults.lastTab)
        tab = Self.initialTab(stored: stored, isExistingInstall: isExistingInstall)
        if stored == nil { remember(tab) }
    }

    /// Вкладка при запуске: последняя запомненная; без неё и с прежними именами вкладок (`conversation`, `translate`,
    /// `balance` от версий с ИИ) — «Общение» (ADR-025).
    static func initialTab(stored: String?, isExistingInstall: Bool) -> AppTab {
        if let stored, let tab = AppTab(rawValue: stored) { return tab }
        return .communication
    }


    /// Открывает место приложения по ссылке пуша. Ссылки на снятые экраны (`conversation`, `translator`, `balance`;
    /// `translator` — старые пуши) ведут в «Общение»; «Возможности» и «Память» — в «Настройки».
    func open(_ link: PushLink) {
        switch link {
        case .communication, .messages, .conversation, .translator, .balance: tab = .communication
        case .capabilities, .settings, .memory:
            tab = .settings
        }
    }

    /// Ссылка «Общения» с кодом: вкладка «Общение» и экран по коду.
    func openLink(code: String) {
        pendingLinkCode = code
        openedLinkThisLaunch = true
        tab = .communication
    }

    /// Ссылка группы с кодом `/g/<код>`: вкладка «Общение» и лист вступления (C-0051).
    func openGroupLink(code: String) {
        pendingGroupCode = code
        openedLinkThisLaunch = true
        tab = .communication
    }

    /// Чат контакта: вкладка «Общение» и экран чата.
    func openChat(contactID: String) {
        pendingChatID = contactID
        tab = .communication
    }

    /// Из «Недавних» для группы открываем чат, в том числе до появления вкладки. Лист набора только для контакта.
    func openCall(contactID: String) {
        if let groupID = GroupChat.groupID(contactID) {
            guard UUID(uuidString: groupID) != nil else { return }
            openChat(contactID: GroupChat.key(groupID))
            return
        }
        pendingCallID = contactID
        tab = .communication
    }

    /// Забирает звонок, который начать (один раз).
    func takePendingCallID() -> String? {
        defer { pendingCallID = nil }
        return pendingCallID
    }

    /// Забирает чат, который открыть (один раз).
    func takePendingChatID() -> String? {
        defer { pendingChatID = nil }
        return pendingChatID
    }

    /// Забирает код открытой ссылки (один раз).
    func takePendingLinkCode() -> String? {
        defer { pendingLinkCode = nil }
        return pendingLinkCode
    }

    /// Забирает код открытой ссылки группы (один раз).
    func takePendingGroupCode() -> String? {
        defer { pendingGroupCode = nil }
        return pendingGroupCode
    }

    /// Запоминает вкладку и отметку «был в «Общении»».
    private func remember(_ tab: AppTab) {
        defaults?.set(tab.storageValue, forKey: StorageKeys.Defaults.lastTab)
        guard tab == .communication, !hasVisitedCommunication else { return }
        hasVisitedCommunication = true
        defaults?.set(true, forKey: StorageKeys.Defaults.communicationVisited)
    }
}
