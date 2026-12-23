//
//  MessagesService.swift
//  Inly · Сервисы / Сообщения
//
//  Что делает: сообщения «Общения» поверх сервера и истории на телефоне: синхронизация ленты порциями, квитанции
//  «доставлено» (и «прочитано» для открытого чата); канал устройства — «печатает…», «в сети», «забери ленту».
//  Действия (отправить, изменить, удалить, реакция, «печатает…») — в `MessagesService+Actions`.
//  Зачем: 2.0-B, Ф9; один долгоживущий источник для списка чатов, экрана чата и ответа из уведомления (ADR-0009).
//  Связи: MessagesBackendProviding, MessagesStore, DeviceChannel, AppContainer (создаёт, будит при выходе на передний
//  план), ContactChatViewModel, CommunicationViewModel; MessagesServiceTests.
//

import Foundation
import Observation

/// Сообщения «Общения».
@MainActor
@Observable
final class MessagesService {
    /// История на телефоне.
    let store: MessagesStore
    /// Кто сейчас печатает (id контактов).
    private(set) var typing: Set<String> = []
    /// «В сети» контактов (по id контакта).
    private(set) var presence: [String: PeerPresence] = [:]
    /// Идёт синхронизация ленты.
    private(set) var isSyncing = false
    /// Чат, открытый на экране: его входящие сразу «прочитаны», пуш о нём не показывается баннером.
    var openChatID: String? {
        didSet {
            guard let openChatID, openChatID != oldValue else { return }
            // Истёкшие за время, пока чат был закрыт, — до показа (C-0068).
            cleaner.purge()
            Task { await markRead(contactID: openChatID) }
        }
    }

    /// Сервер сообщений.
    @ObservationIgnored let backend: any MessagesBackendProviding
    /// Канал устройства (nil — тесты и превью без сети).
    @ObservationIgnored private let channel: DeviceChannel?
    /// Часы.
    @ObservationIgnored let now: () -> Date
    /// Фото профиля контакта сменилось (id контакта, версия; ставит контейнер — версия уходит в CommunicationService).
    @ObservationIgnored var onProfile: ((String, Int?) -> Void)?
    /// Кадры учётной записи (C-0040): привязка, отвязка устройства, ответ на другом устройстве.
    @ObservationIgnored var onAccount: ((DeviceChannelEvent) -> Void)?
    /// Ключи шифрования собеседника (nil — моих устройств) сменились (C-0049): кэш связок — заново.
    @ObservationIgnored var onKeysChanged: ((String?) -> Void)?
    /// Группы (C-0051): каталог групп для экранов и шифрования; nil — без групп (тесты, превью).
    @ObservationIgnored var groups: GroupsService?
    /// Кадр group_changed (C-0051): группа изменилась — перечитать её (ставит контейнер).
    @ObservationIgnored var onGroupChanged: ((String) -> Void)?
    /// Группа текущего звонка, даже если пользователь уже вышел из чата или ответил через CallKit.
    @ObservationIgnored var currentCallGroupID: (() -> String?)?
    /// После переподключения запросить актуальный звонок открытой группы и текущий разговор.
    @ObservationIgnored var onGroupCallRefresh: ((String) -> Void)?
    /// Кадр channel_post (C-0073): перечитать посты канала.
    @ObservationIgnored var onChannelPost: ((String) -> Void)?
    /// Кадр channel_key_needed (C-0073): проверить заявки на ключ канала.
    @ObservationIgnored var onChannelKeyNeeded: ((String) -> Void)?
    /// Учётная запись восстановлена по фразе (C-0050): ключи шифрования на сервере проверить заново.
    @ObservationIgnored var recheckKeys: (() -> Void)?
    /// Общий закреп чата пришёл лентой (id контакта, id сообщения, закреплено; ставит контейнер — в ContactsStore).
    @ObservationIgnored var onPinned: ((String, String, Bool) -> Void)?
    /// Скачивать ли вложение этого вида сразу (ставит контейнер по «Данным и хранилищу» и сети; Ф9b).
    @ObservationIgnored var shouldAutoDownload: (ChatAttachment.Kind) -> Bool = { $0 == .image || $0 == .voice }
    /// Есть ли контакт в списке (ставит контейнер из CommunicationService).
    @ObservationIgnored var knowsContact: (String) -> Bool = { _ in true }
    /// Входящее от контакта, которого нет в списке (чат удалён у себя, собеседник написал снова): контейнер обновляет
    /// контакты — чат возвращается сразу, а не после перезапуска (приёмка 16.10).
    @ObservationIgnored var onUnknownSender: (() -> Void)?
    /// Сообщения включены на сервере (ставит контейнер из кошелька).
    @ObservationIgnored var isAvailable: () -> Bool = { true }
    /// Когда последний раз ушло «печатает…» по чату.
    @ObservationIgnored var typingSentAt: [String: Date] = [:]
    /// Идёт проход очереди «не отправлено» (C-0033).
    @ObservationIgnored var resending = false
    /// Гашение «печатает…» собеседника без нового сигнала.
    @ObservationIgnored private var typingExpiry: [String: Task<Void, Never>] = [:]
    /// Пока шла синхронизация, сервер сказал «есть новое» — пройти ещё раз.
    @ObservationIgnored private var syncAgain = false
    /// Журнал.
    @ObservationIgnored let log = AppLog.shared
    /// Таймер исчезающих группы по id (`disappear_s`, C-0068), секунды; `0` — выключен (ставит контейнер).
    @ObservationIgnored var groupTimer: (String) -> Int = { _ in 0 }
    /// Чистильщик исчезающих (C-0068).
    @ObservationIgnored let cleaner: DisappearingCleaner

    /// Сервис над сервером, историей и каналом; без побочных эффектов (подключение — `activate`).
    init(backend: any MessagesBackendProviding, store: MessagesStore, channel: DeviceChannel? = nil,
         now: @escaping () -> Date = Date.init) {
        self.backend = backend
        self.store = store
        self.channel = channel
        self.now = now
        cleaner = DisappearingCleaner(store: store, now: now)
        cleaner.onPurged = { [weak self] contactID, ids in
            for id in ids { self?.onPinned?(contactID, id, false) }
        }
        channel?.onEvent = { [weak self] event in self?.handle(event) }
        // Канал открылся (сеть вернулась): лента, затем очередь «не отправлено» (C-0033).
        channel?.onOpen = { [weak self] in
            // За время обрыва могли исключить из группы или завершить звонок без доставки кадра.
            let openGroup = GroupChat.groupID(self?.openChatID)
            if let groupID = openGroup {
                self?.onGroupChanged?(groupID)
                self?.onGroupCallRefresh?(groupID)
            }
            if let inCall = self?.currentCallGroupID?(), inCall != openGroup {
                self?.onGroupChanged?(inCall)
                self?.onGroupCallRefresh?(inCall)
            }
            Task {
                await self?.sync()
                await self?.resendPending()
            }
        }
    }

    // MARK: - Жизненный цикл

    /// Приложение на переднем плане (флаги сервера могут прийти позже — `availabilityChanged`).
    @ObservationIgnored private var wantsActive = false

    /// Приложение на переднем плане: канал и лента.
    func activate() {
        wantsActive = true
        // Истёкшие за время, пока приложение было закрыто или в фоне, — сразу; дальше — будильник (C-0068).
        cleaner.purge()
        guard isAvailable() else { return }
        channel?.start()
        Task { await sync() }
    }

    /// Пришли флаги сервера: при первой установке конфига ещё нет и `activate` выходит — канал стартует здесь (ERR-0065).
    func availabilityChanged() {
        if wantsActive { activate() }
    }

    /// Приложение ушло в фон: канал закрыт, «печатает…» погашено, история на диск.
    func deactivate() {
        wantsActive = false
        channel?.stop()
        for task in typingExpiry.values { task.cancel() }
        typingExpiry.removeAll()
        typing.removeAll()
        cleaner.stop()
        store.flush()
    }

    // MARK: - Лента

    /// Забирает ленту порциями до конца; новые входящие — квитанции.
    func sync() async {
        guard isAvailable() else { return }
        if isSyncing {
            syncAgain = true
            return
        }
        isSyncing = true
        defer { isSyncing = false }
        repeat {
            syncAgain = false
            do {
                // Порций за этот проход.
                var pages = 0
                var more = true
                while more, pages < MessagesTuning.feedMaxPages {
                    let page = try await backend.feed(since: store.cursor, limit: MessagesTuning.feedPageLimit)
                    var copies: [ChatMessage] = []
                    // Уже истёкшие и неизвестные сервисные (C-0068): в историю не попали, квитанция — всё равно.
                    var dropped: [String] = []
                    let fresh = store.apply(page.items, next: page.next, copies: &copies, now: now(), dropped: &dropped)
                    // Общий закреп: поменялся у меня или у собеседника.
                    for item in page.items where !dropped.contains(item.id) {
                        if let pinned = item.pinned, let contactID = item.contactID { onPinned?(contactID, item.id, pinned) }
                    }
                    // Прежние координаты трансляции не хранятся: новые сразу на диск, кэш расшифровки стирается (C-0118).
                    if page.items.contains(where: { $0.location != nil }) { store.flush() }
                    if !dropped.isEmpty {
                        store.flush()
                        try? await backend.acknowledge(ids: Array(Set(dropped)), read: false, cursor: page.next)
                    }
                    cleaner.purge()
                    await received(fresh, cursor: page.next)
                    await mirrored(copies, cursor: page.next)
                    more = page.more && !page.items.isEmpty
                    pages += 1
                }
            } catch {
                log.note(.talk, "сообщения: лента не загрузилась (\(MessageFailure(error).code))")
                return
            }
        } while syncAgain
    }

    /// Новые входящие: квитанции (открытый чат — сразу «прочитано»).
    private func received(_ fresh: [ChatMessage], cursor: Int) async {
        guard !fresh.isEmpty else { return }
        log.note(.talk, "сообщения: новых входящих — \(fresh.count)")
        // Вложения: фото и голосовые — сразу, остальное — по правилу «Данных и хранилища».
        autoDownload(fresh)
        // Отправитель не в списке — список контактов заново (удалённый чат вернётся).
        if fresh.contains(where: { !knowsContact($0.contactID) }) { onUnknownSender?() }
        // Открытый чат: его новые читаются сразу.
        let readIDs = openChatID.map { store.markRead(contactID: $0, at: now()) } ?? []
        let deliveredIDs = fresh.map(\.id).filter { !readIDs.contains($0) }
        for message in fresh {
            store.update(id: message.id, contactID: message.contactID) { $0.deliveredAt = $0.deliveredAt ?? self.now() }
        }
        // Сначала история на диск, потом квитанции: по квитанции сервер стирает тело (ADR-0027). С отложенной записью
        // приложение, уснувшее в фоне или закрытое в эти полсекунды, теряло сообщение навсегда — лента отдавала его
        // заново уже пустым (владелец 19.10: «нужно, чтобы всё сохранялось», ERR-0265).
        store.flush()
        if !deliveredIDs.isEmpty { try? await backend.acknowledge(ids: deliveredIDs, read: false, cursor: cursor) }
        if !readIDs.isEmpty { try? await backend.acknowledge(ids: readIDs, read: true, cursor: cursor) }
    }

    /// Свои сообщения с другого моего устройства (десктоп): файл — как у входящих, квитанция — сервер стирает копию (C-0042).
    private func mirrored(_ copies: [ChatMessage], cursor: Int) async {
        guard !copies.isEmpty else { return }
        log.note(.talk, "сообщения: своих с другого устройства — \(copies.count)")
        autoDownload(copies)
        store.flush()
        let ids = Array(Set(copies.map(\.id)))
        try? await backend.acknowledge(ids: ids, read: false, cursor: cursor)
    }

    /// Отмечает входящие чата прочитанными и шлёт квитанцию.
    func markRead(contactID: String) async {
        let ids = store.markRead(contactID: contactID, at: now())
        guard !ids.isEmpty else { return }
        try? await backend.acknowledge(ids: ids, read: true, cursor: store.cursor)
    }

    // MARK: - Состояние чата

    /// Собеседник печатает.
    func isTyping(_ contactID: String) -> Bool { typing.contains(contactID) }

    // MARK: - Канал устройства

    /// Кадр канала: курсор — синхронизация, «печатает…» — с гашением, «в сети» — в состояние.
    func handle(_ event: DeviceChannelEvent) {
        switch event {
        case .hello(let seq, let presence):
            self.presence = presence
            if seq > store.cursor { Task { await sync() } }
        case .sync(let seq):
            if seq > store.cursor { Task { await sync() } }
        case .typing(let contactID, let on):
            setTyping(on, contactID: contactID)
        case .presence(let contactID, let value):
            presence[contactID] = value
            if !value.online { setTyping(false, contactID: contactID) }
        case .profile(let contactID, let version):
            onProfile?(contactID, version)
        case .deviceLinked, .deviceUnlinked, .callAnsweredElsewhere, .labelsRequest, .labelsSet, .historyRequest, .photosRequest, .contactsChanged,
             .groupCall, .groupCallEnded:
            onAccount?(event)
        case .keysChanged(let contactID):
            onKeysChanged?(contactID)
        case .groupChanged(let groupID):
            onGroupChanged?(groupID)
        case .channelPost(let groupID):
            onChannelPost?(groupID)
        case .channelKeyNeeded(let groupID):
            onChannelKeyNeeded?(groupID)
        }
    }

    /// «Печатает…» собеседника: включается на `MessagesTuning.typingTimeout`, новый сигнал продлевает.
    private func setTyping(_ on: Bool, contactID: String) {
        typingExpiry[contactID]?.cancel()
        typingExpiry[contactID] = nil
        guard on else {
            typing.remove(contactID)
            return
        }
        typing.insert(contactID)
        typingExpiry[contactID] = Task { @MainActor [weak self] in
            try? await Task.sleep(nanoseconds: UInt64(MessagesTuning.typingTimeout * 1_000_000_000))
            guard !Task.isCancelled else { return }
            self?.typing.remove(contactID)
        }
    }

    /// Кадр в открытый канал устройства как есть (метки привязанным устройствам, C-0040); канал закрыт — пропадает.
    func sendChannelFrame(_ object: [String: Any]) {
        channel?.send(object)
    }

    /// Шлёт кадр «печатает…» в канал.
    func sendTyping(_ on: Bool, contactID: String) {
        // Группа (C-0051): ключ чата g:<id> — кадр с group_id, сервер разошлёт участникам.
        if let group = GroupChat.groupID(contactID) {
            channel?.send(["type": "typing", "group_id": group, "on": on])
        } else {
            channel?.send(["type": "typing", "contact_id": contactID, "on": on])
        }
    }
}
