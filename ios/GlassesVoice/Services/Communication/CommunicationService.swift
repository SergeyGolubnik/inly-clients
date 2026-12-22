//
//  CommunicationService.swift
//  Inly · Сервисы / Общение
//
//  Что делает: состояние вкладки «Общение» поверх сервера: контакты, недавние звонки, «Заблокированные»; намерения —
//  приглашение, погашение кода, ссылка, язык собеседника, удаление, блок. Метки контактов — в `ContactsStore`.
//  Зачем: один долгоживущий источник для вкладки, карточки контакта, листа приглашения и «Заблокированных» (их
//  ViewModel лёгкие и создаются во View); сеть и разбор ошибок — здесь, не во View (ADR-0009).
//  Связи: CommunicationBackendProviding, ContactsStore, AppContainer (создаёт), CommunicationViewModel,
//  InviteViewModel, ContactDetailViewModel, IncomingLinkViewModel, BlockedContactsViewModel.
//

import Foundation
import Observation

/// Контакты, недавние и блоки «Общения».
@MainActor
@Observable
final class CommunicationService {
    /// Контакты с сервера (порядок сервера: последние звонки выше).
    private(set) var contacts: [ContactRecord] = []
    /// Недавние звонки — журнал этого iPhone (ADR-051), новые сверху.
    private(set) var recent: [RecentCall] = []
    /// «Заблокированные».
    private(set) var blocks: [BlockRecord] = []
    /// Идёт загрузка списка.
    private(set) var isLoading = false
    /// Список хотя бы раз загружен (до этого — без пустого состояния «нет контактов»).
    private(set) var hasLoaded = false
    /// Демо-данные загружены (`loadDemo`): сервер не опрашивается, иначе пустой ответ стёр бы их и метки (13.10).
    private var isDemo = false
    /// Последняя ошибка загрузки (для карточки ошибки на вкладке).
    private(set) var loadFailure: CallFailure?

    /// Сервер «Общения».
    @ObservationIgnored private let backend: any CommunicationBackendProviding
    /// Локальные метки и имя.
    let store: ContactsStore
    /// Журнал.
    @ObservationIgnored private let log = AppLog.shared
    /// Контакт удалён у себя: его чат стирается с телефона (2.0-B, Ф9; ставит AppContainer).
    @ObservationIgnored var onContactDeleted: ((String) -> Void)?

    /// Как получено приглашение (значения не менять — их пишет журнал и передаёт экран).
    enum RedeemVia: String {
        /// Камерой на листе «Пригласить».
        case qr
        /// Ссылкой (Universal Link, QR камерой iPhone, `inly://c/…`).
        case link
        /// Код вручную.
        case manualCode = "manual_code"
    }

    /// Сервис над сервером и локальным хранилищем.
    init(backend: any CommunicationBackendProviding, store: ContactsStore) {
        self.backend = backend
        self.store = store
        recent = store.callJournal
    }

    /// Звонок закончился (ставит AppContainer из `CallEngine.onCallEnded`): в журнал и в ленту.
    func record(_ call: RecentCall) {
        store.recordCall(call)
        if !isDemo { recent = store.callJournal }
    }

    /// Контакт по id.
    func contact(id: String) -> ContactRecord? {
        contacts.first { $0.id == id }
    }

    /// Загружает контакты (недавние — из журнала на iPhone); ошибка — `loadFailure` (список остаётся прежним).
    func refresh() async {
        guard !isLoading, !isDemo else { return }
        isLoading = true
        defer { isLoading = false }
        do {
            contacts = try await backend.contacts()
            recent = store.callJournal
            store.prune(keeping: Set(contacts.map(\.id)))
            loadFailure = nil
            hasLoaded = true
        } catch {
            loadFailure = Self.failure(error)
            log.note(.talk, "общение: список не загрузился (\(loadFailure.map(String.init(describing:)) ?? "?"))")
        }
    }

    /// Загружает «Заблокированные».
    func refreshBlocks() async throws {
        blocks = try await backend.blocks()
    }

    /// Новое приглашение в контакты с моим именем.
    func createInvite() async throws -> InviteTicket {
        try await backend.createInvite(label: store.trimmedDisplayName)
    }

    /// Код для «Моего QR» — личная ссылка (ADR-041): сервер на повторный запрос отдаёт ту же, коды не плодятся (H-0006).
    func inviteForMyQR() async throws -> InviteTicket {
        try await createInvite()
    }

    /// Действующие приглашения (новые сверху) — лист «Мои приглашения».
    func invites() async throws -> [ActiveInvite] {
        try await backend.listInvites()
    }

    /// Состояние ссылки (звонок или приглашение).
    func link(code: String) async throws -> LinkInfo {
        try await backend.link(code: code)
    }

    /// Гасит приглашение: контакт появляется в списке; имя пригласившего — для «Как записать?».
    func redeem(code: String, via: RedeemVia) async throws -> (contact: ContactRecord, fromLabel: String?) {
        let result = try await backend.redeemInvite(code: code)
        upsert(result.contact)
        log.note(.talk, "общение: контакт добавлен по коду")
        return result
    }

    /// Отзывает своё приглашение (ошибки не важны: код и так истечёт).
    func revoke(code: String) async {
        try? await backend.revokeInvite(code: code)
    }

    /// Отзывает приглашение из списка «Мои приглашения»: ошибку показывает экран, строка остаётся.
    func revokeInvite(code: String) async throws {
        try await backend.revokeInvite(code: code)
        log.note(.talk, "общение: приглашение отозвано")
    }

    /// «Без звука» (Ф9c): сервер перестаёт слать пуш о сообщениях этого контакта; без ответа сервера — запись меняется здесь.
    func setMuted(_ muted: Bool, for contactID: String) async throws {
        if let updated = try await backend.setContactMuted(id: contactID, muted: muted) {
            upsert(updated)
        } else if let index = contacts.firstIndex(where: { $0.id == contactID }) {
            contacts[index].muted = muted
        }
        log.note(.talk, muted ? "общение: чат без звука" : "общение: звук чата включён")
    }

    /// Фото контакта сменилось (кадр канала `profile`): новая версия — строки и экраны подтянут фото.
    func setAvatarVersion(_ version: Int?, for contactID: String) {
        guard let index = contacts.firstIndex(where: { $0.id == contactID }), contacts[index].avatarVersion != version else { return }
        contacts[index].avatarVersion = version
    }

    /// Удаляет контакт у себя и его метку.
    func delete(contactID: String) async throws {
        try await backend.deleteContact(id: contactID)
        contacts.removeAll { $0.id == contactID }
        store.setLabel("", for: contactID)
        store.setFavorite(false, for: contactID)
        store.forgetCalls(contactID: contactID)
        recent = store.callJournal
        onContactDeleted?(contactID)
        log.note(.talk, "общение: контакт удалён")
    }

    /// Блокирует или разблокирует контакт.
    func setBlocked(_ blocked: Bool, contactID: String) async throws {
        try await backend.setContactBlocked(id: contactID, blocked: blocked)
        if let index = contacts.firstIndex(where: { $0.id == contactID }) { contacts[index].blocked = blocked }
        if !blocked { blocks.removeAll { $0.contactID == contactID } }
        log.note(.talk, blocked ? "общение: контакт заблокирован" : "общение: контакт разблокирован")
    }

    /// Блокирует гостя по ссылке после звонка (на 24 ч).
    func blockCallPeer(callID: String) async throws {
        try await backend.blockCallPeer(callID: callID)
        log.note(.talk, "общение: гость по ссылке заблокирован на 24 ч")
    }

    /// Снимает блок по записи «Заблокированных».
    func unblock(_ record: BlockRecord) async throws {
        try await backend.unblock(id: record.id)
        blocks.removeAll { $0.id == record.id }
        if let contactID = record.contactID, let index = contacts.firstIndex(where: { $0.id == contactID }) {
            contacts[index].blocked = false
        }
    }

    /// Добавляет или обновляет контакт в списке.
    private func upsert(_ contact: ContactRecord) {
        if let index = contacts.firstIndex(where: { $0.id == contact.id }) {
            contacts[index] = contact
        } else {
            contacts.insert(contact, at: 0)
        }
        hasLoaded = true
    }

    /// Ошибка как `CallFailure` (сеть и прочее — `network`).
    static func failure(_ error: Error) -> CallFailure {
        (error as? CallFailure) ?? .network(error.localizedDescription)
    }

    #if DEBUG
    /// Демо-данные превью: два контакта, недавний звонок, гость в блоке.
    func loadDemo(contacts: [ContactRecord], recent: [RecentCall], blocks: [BlockRecord] = []) {
        self.contacts = contacts
        self.recent = recent
        self.blocks = blocks
        hasLoaded = true
        isDemo = true
    }
    #endif
}
