//
//  CallViewModel.swift
//  Inly · Звонок · Модель экрана
//
//  Что делает: экран звонка поверх CallEngine: стадия (соединяемся / ждём собеседника по ссылке с QR / звоним / идёт /
//  связь восстанавливается / завершён), имя и инициалы собеседника, таймер, баннер перевода, предупреждения, субтитры,
//  «Звук выкл.», «Звук» (телефон у уха / динамик / гарнитуры), «Завершить»; после конца — причина, длительность,
//  «Перезвонить» (по той же ссылке), блок гостя, жалоба. Ссылка-звонок сама открывает «Поделиться» один раз с текстом на
//  языке собеседника. Фаза 5 (12.10): входящий без CallKit (экран ответа), свернуть звонок в плашку.
//  Зачем: один экран для всех видов звонка (план «Общение» §5 сценарии 2, 5–8); модель не копирует состояние движка —
//  только вычисляет поверх него (ADR-0009).
//  Связи: CallEngine, ContactsStore (метки), CommunicationService (блок, жалоба), CallShareText, CallFailure+Display,
//  CallEndReason+Display, CallScreen (MainTabView); видео — CallViewModel+Video.
//

import Foundation
import Observation
import UIKit

/// Модель экрана звонка.
@MainActor
@Observable
final class CallViewModel {
    /// Стадия экрана.
    enum Stage: Equatable {
        /// Входящий звонит (экран ответа приложения — только без CallKit).
        case incoming
        /// Создаём звонок и подключаем реле.
        case connecting
        /// Ссылка создана, собеседник ещё не открыл её (QR и «Отправить ссылку ещё раз»).
        case waitingForGuest
        /// Звоним контакту.
        case ringing
        /// Разговор.
        case active
        /// Связь восстанавливается.
        case reconnecting
        /// Звонок завершён или не начался.
        case ended
    }

    /// Лист «Поделиться» ссылкой-звонком.
    var showsShareSheet = false
    /// Лист жалобы.
    /// Лист чата с гостем по ссылке (2.0-B, вопрос 11a).
    var showsChat = false
    /// Гость заблокирован (кнопка блока скрывается).
    private(set) var guestBlocked = false

    /// Звонки (видео — CallViewModel+Video).
    let calls: CallEngine
    /// «Общение» (метки, блок).
    private let communication: CommunicationService
    /// Ссылка, которую лист «Поделиться» уже открывал сам (на одну ссылку — один раз).
    @ObservationIgnored private var autoSharedLink: URL?
    /// Номер свёрнутого звонка (`CallEngine.serial`); новый звонок открывается развёрнутым.
    private var minimizedSerial: Int?
    /// Меню «Звук» сейчас (тесты — свои пункты).
    @ObservationIgnored private let routeOptions: @MainActor () -> [CallAudioRouteOption]

    /// Модель над движком звонков и «Общением».
    init(calls: CallEngine, communication: CommunicationService,
         routeOptions: @escaping @MainActor () -> [CallAudioRouteOption] = { CallAudioRouteCatalog.liveOptions() }) {
        self.calls = calls
        self.communication = communication
        self.routeOptions = routeOptions
    }

    /// Модель над контейнером приложения.
    convenience init(container: AppContainer) {
        self.init(calls: container.calls, communication: container.communication,
                  routeOptions: { [calls = container.calls] in calls.routeOptions() })
        avatars = container.avatars
    }

    // MARK: - Стадия и собеседник

    /// Экран звонка показан (от создания звонка до «Закрыть»), если не свёрнут; входящий под CallKit показывает система.
    var isPresented: Bool {
        if calls.phase == .idle || isMinimized { return false }
        return !(calls.phase == .incoming && calls.usesSystemUI)
    }

    /// Звонок свёрнут в плашку.
    var isMinimized: Bool { minimizedSerial == calls.serial }

    /// Плашка «Вернуться к звонку» видна: звонок свёрнут и ещё идёт.
    var showsMiniBar: Bool { isMinimized && calls.phase.isLive && calls.phase != .incoming }

    /// «Свернуть»: звонок продолжается, приложение — под плашкой.
    func minimize() {
        minimizedSerial = calls.serial
    }

    /// Касание плашки — снова экран звонка.
    func restore() {
        minimizedSerial = nil
    }

    /// Подпись плашки: имя и таймер («Аня · 3:05»).
    func miniBarDetail(at now: Date) -> String {
        [peerName, elapsedText(at: now) ?? statusText].compactMap { $0 }.joined(separator: " · ")
    }

    /// Стадия.
    var stage: Stage {
        switch calls.phase {
        case .incoming: return .incoming
        case .idle, .starting: return .connecting
        case .ringing: return isLinkCall && !calls.peerConnected ? .waitingForGuest : (isLinkCall ? .connecting : .ringing)
        case .active: return .active
        case .reconnecting: return .reconnecting
        case .ended: return .ended
        }
    }

    /// Звонок по ссылке (исходящий).
    private var isLinkCall: Bool {
        guard calls.role == .caller, case .link = calls.lastCallRequest?.target else { return false }
        return true
    }

    /// Контакт звонка (исходящий или входящий).
    private var contactID: String? { calls.peerContactID }

    /// Имя собеседника.
    var peerName: String {
        if let contactID { return communication.store.label(for: contactID) ?? L10n.Communication.contactUnnamed }
        // Ответ по ссылке: звонит владелец ссылки — его имя из ссылки, а не «Гость по ссылке» (TF-3, 13.10).
        if calls.role == .calleeByLink { return calls.linkCallerName ?? L10n.Call.incomingUnknownName }
        return calls.role == .callee ? L10n.Call.incomingUnknownName : L10n.Call.peerGuest
    }

    /// Фото собеседника-контакта; nil — инициалы (звонок по ссылке — без фото).
    var peerAvatar: UIImage? {
        guard let contactID else { return nil }
        return avatars?.image(for: contactID, version: communication.contact(id: contactID)?.avatarVersion)
    }

    /// Фото профиля (ставит `init(container:)`; nil — тесты без фото).
    @ObservationIgnored var avatars: AvatarStore?

    /// Инициалы собеседника (пусто — сова).
    var peerInitials: String {
        guard let contactID, let label = communication.store.label(for: contactID) else { return "" }
        return InlyAvatar.initials(of: label)
    }

    /// Строка статуса под именем (кроме разговора — там таймер).
    var statusText: String? {
        if calls.isOnHold, stage == .active || stage == .reconnecting { return L10n.Call.stateOnHold }
        switch stage {
        case .incoming: return L10n.Call.incomingPlain
        case .connecting: return L10n.Call.stateConnecting
        case .waitingForGuest: return L10n.Call.waitingTitle
        case .ringing: return L10n.Call.stateRinging
        case .reconnecting: return L10n.Call.stateReconnecting
        case .active: return calls.peerOnHold ? L10n.Call.statePeerOnHold : nil
        case .ended: return L10n.Call.endedTitle
        }
    }

    /// Таймер разговора «3:05» от ответа; до ответа — `nil`.
    func elapsedText(at now: Date) -> String? {
        guard let answeredAt = calls.answeredAt, stage == .active || stage == .reconnecting else { return nil }
        return RecentCallRowModel.duration(max(0, Int(now.timeIntervalSince(answeredAt))))
    }

    // MARK: - Ссылка

    /// Ссылка-звонок (для QR и «Поделиться»).
    var linkURL: URL? { isLinkCall ? calls.ticket?.link : nil }

    /// Что отправить: текст на языке собеседника со ссылкой.
    var shareItems: [Any] {
        guard let url = linkURL else { return [] }
        return [CallShareText.call(url, language: CallLanguageCatalog.interfaceLanguage)]
    }

    /// Ссылка появилась — открыть «Поделиться» один раз (вью зовёт при смене `linkURL`).
    func linkAppeared() {
        guard let url = linkURL, autoSharedLink != url else { return }
        autoSharedLink = url
        showsShareSheet = true
    }

    /// «Отправить ссылку ещё раз».
    func shareAgain() {
        showsShareSheet = true
    }

    /// Лист «Поделиться» закрыт (`nil` — отменили).
    func shared(channel: String?) {
    }

    // MARK: - Разговор

    /// Предупреждение сервера: «скоро предел» или «баланс заканчивается».
    var warningText: String? {
        guard let warning = calls.warning else { return nil }
        return warning.kind == "reserve_warning" ? L10n.Call.warningBalance : L10n.Call.warningEndsSoon
    }

    /// Субтитры обеих сторон.
    var subtitles: [CallSubtitle] { calls.subtitles }

    /// Подпись реплики.
    func speakerName(_ line: CallSubtitle) -> String {
        line.speaker == .me ? L10n.Call.subtitleMe : (contactID != nil ? peerName : L10n.Call.subtitlePeer)
    }

    /// Реплика справа налево (арабский, иврит).
    func isRightToLeft(_ line: CallSubtitle) -> Bool {
        ScriptDirection.isRightToLeft(line.text)
    }

    /// Микрофон выключен.
    var isMuted: Bool { calls.isMuted }

    /// Звонок на удержании (сотовый поверх) — баннер с «Продолжить».
    var isOnHold: Bool { calls.isOnHold && (stage == .active || stage == .reconnecting) }

    /// «Продолжить» после удержания.
    func resumeFromHold() {
        calls.resumeFromHold()
    }

    /// «Звук выкл.» / «Звук вкл.».
    func toggleMute() {
        calls.setMuted(!calls.isMuted)
    }

    /// «Завершить» (или отменить до ответа).
    func hangUp() {
        calls.hangUp()
    }

    // MARK: - Звук

    /// Пункты меню «Звук»: телефон у уха, динамик, гарнитуры; отмечен текущий маршрут.
    var audioRouteItems: [InlyAudioRouteButton.Item] {
        // Текущий маршрут (до старта звука — «у уха»).
        let current = calls.currentRoute
        return routeOptions().map { option in
            InlyAudioRouteButton.Item(id: Self.itemID(option.route), title: option.displayName, symbol: option.symbol,
                                      isSelected: option.route == current)
        }
    }

    /// Выбор пункта меню «Звук».
    func selectAudioRoute(_ id: String) {
        guard let option = routeOptions().first(where: { Self.itemID($0.route) == id }) else { return }
        calls.selectRoute(option.route)
    }

    /// Идентификатор пункта меню по маршруту.
    private static func itemID(_ route: CallAudioRoute) -> String {
        switch route {
        case .receiver: return "receiver"
        case .speaker: return "speaker"
        case .port(let uid): return "port:\(uid)"
        }
    }

    // MARK: - Входящий (без CallKit)

    /// «Ответить» на экране входящего.
    func answerIncoming() async {
        _ = await calls.answerIncoming()
    }

    /// «Отклонить» на экране входящего.
    func declineIncoming() {
        calls.declineIncoming()
    }

    // MARK: - Конец

    /// Пояснение причины конца или отказа; микрофон запрещён у отвечающего — «чтобы отвечать на звонки» (Ф8 19.10:
    /// iPhone 14 ответил на входящий и читал «чтобы звонить»).
    var endedReasonText: String? {
        if calls.lastFailure == .microphoneDenied, calls.role != .caller { return L10n.Call.micDeniedAnswer }
        if let failure = calls.lastFailure { return failure.displayText }
        if case .ended(let reason) = calls.phase { return reason.displayText }
        return nil
    }

    /// Длительность разговора: от ответа до конца звонка (не до «сейчас» — иначе растёт при перерисовке, TF-3 13.10).
    var endedDurationText: String? {
        guard case .ended = calls.phase, let answeredAt = calls.answeredAt else { return nil }
        let end = calls.endedAt ?? answeredAt
        return L10n.Call.endedDuration(RecentCallRowModel.duration(max(0, Int(end.timeIntervalSince(answeredAt)))))
    }

    /// Отказ из-за микрофона — кнопка «Открыть Настройки».
    var needsMicrophoneSettings: Bool { calls.lastFailure?.needsMicrophoneSettings == true }

    /// Отказ из-за баланса — кнопка «Позвонить без перевода».

    /// Подпись «Перезвонить» (по ссылке — «по той же ссылке», если её ещё можно открыть).
    var recallTitle: String? {
        guard calls.role == .caller, calls.lastCallRequest != nil, !needsMicrophoneSettings else { return nil }
        if isLinkCall, case .ended(let reason) = calls.phase, reason.allowsRecallByLink, calls.ticket?.code != nil {
            return L10n.Call.endedRecallLink
        }
        return L10n.Call.endedRecall
    }

    /// Можно заблокировать гостя по ссылке (звонок с ним был).
    var canBlockGuest: Bool { isLinkCall && calls.answeredAt != nil && !guestBlocked }

    /// Можно пожаловаться (разговор был, не «Сове»).

    /// «Перезвонить».
    func recall() async {
        await calls.recall()
    }

    /// «Открыть Настройки» (микрофон).
    func openSettings() {
        guard let url = URL(string: UIApplication.openSettingsURLString) else { return }
        UIApplication.shared.open(url)
    }

    /// «Заблокировать на 24 часа» гостя по ссылке.
    func blockGuest() async {
        guard let callID = calls.ticket?.callID else { return }
        if (try? await communication.blockCallPeer(callID: callID)) != nil { guestBlocked = true }
    }

    /// «Закрыть» экран конца звонка.
    func close() {
        calls.dismissEnded()
        guestBlocked = false
        autoSharedLink = nil
    }

    /// Кнопка «Чат» нужна: звонок по ссылке с гостем браузера идёт (2.0-B, вопрос 11a).
    var canChat: Bool { calls.canChatWithGuest }

    /// Непрочитанные реплики гостя (кнопка «Чат» с числом).
    var chatUnread: Int { calls.guestChat.unread }

    /// Модель листа чата.
    func makeChatViewModel() -> CallChatViewModel {
        CallChatViewModel(calls: calls)
    }

    /// «Чат».
    func openChat() {
        showsChat = true
    }
}
