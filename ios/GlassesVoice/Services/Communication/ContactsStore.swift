//
//  ContactsStore.swift
//  Inly · Сервисы / Общение
//
//  Что делает: всё «Общения», что живёт только на этом iPhone: метки контактов (имя видите только вы), «Как вас
//  называть?», последний выбранный язык звонка и приглашения, галочка «Показывать моё имя в превью»; закреплённые чаты,
//  архив (2.0-B, Ф9c); удалённые звонки «По ссылке».
//  Зачем: сервер меток не хранит — иначе в App Privacy появляется тип «Имя» (план §3 «Идентичность и контакты»);
//  последний выбор языков запоминается, чтобы звонок был в 3 касания (§5 сценарий 2).
//  Связи: StorageKeys.Defaults (displayName, contactLabels, callMyLanguage, callPreviewName),
//  CommunicationService, CallSetupViewModel, InviteViewModel, ContactDetailViewModel; ContactsStoreTests.
//

import Foundation
import Observation

/// Локальные данные «Общения».
@MainActor
@Observable
final class ContactsStore {
    /// Хранилище настроек.
    @ObservationIgnored private let defaults: UserDefaults
    /// Метки контактов: id → имя.
    private(set) var labels: [String: String] {
        didSet {
            guard labels != oldValue else { return }
            onLabelsChange?()
            // Имя в заголовке пуша (C-0038): только настоящие настройки, не тесты/превью.
            if defaults === UserDefaults.standard { NotificationNames.mirror(labels: labels) }
        }
    }
    /// Метки изменились — обновить фразы Siri с именами контактов (ставит контейнер; Ф10 «Общения», 16.10).
    @ObservationIgnored var onLabelsChange: (() -> Void)?
    /// Имя пользователя для приглашений; пусто — ещё не спрашивали.
    var displayName: String {
        didSet { defaults.set(displayName, forKey: StorageKeys.Defaults.displayName) }
    }
    /// Последний «Я говорю»; `nil` — язык интерфейса.
    var myLanguage: String? {
        didSet { defaults.set(myLanguage, forKey: StorageKeys.Defaults.callMyLanguage) }
    }
    /// Показывать моё имя в превью ссылки-звонка (по умолчанию да, §5 сценарий 3).
    var showsNameInPreview: Bool {
        didSet { defaults.set(showsNameInPreview, forKey: StorageKeys.Defaults.callPreviewName) }
    }

    /// Начинать звонок без гарнитуры на «Динамике» (по умолчанию нет — у уха, как в WhatsApp; фаза 5).
    var callStartsOnSpeaker: Bool {
        didSet { defaults.set(callStartsOnSpeaker, forKey: StorageKeys.Defaults.callStartsOnSpeaker) }
    }

    /// Озвучивать подсказку «по очереди» в машине, гарнитуре и очках (по умолчанию да; фаза 5, план §7).
    var callSpokenHint: Bool {
        didSet { defaults.set(callSpokenHint, forKey: StorageKeys.Defaults.callSpokenHint) }
    }

    /// Автозагрузка фото (Ф9b «Данные и хранилище»; по умолчанию — всегда).
    var autoDownloadPhotos: AutoDownloadRule {
        didSet { defaults.set(autoDownloadPhotos.rawValue, forKey: StorageKeys.Defaults.autoDownloadPhotos) }
    }

    /// Автозагрузка видео (по умолчанию — по Wi‑Fi).
    var autoDownloadVideos: AutoDownloadRule {
        didSet { defaults.set(autoDownloadVideos.rawValue, forKey: StorageKeys.Defaults.autoDownloadVideos) }
    }

    /// Автозагрузка документов (по умолчанию — по Wi‑Fi).
    var autoDownloadDocuments: AutoDownloadRule {
        didSet { defaults.set(autoDownloadDocuments.rawValue, forKey: StorageKeys.Defaults.autoDownloadDocuments) }
    }

    /// Крупные карточки на вкладке чатов. Выключение сохраняет выбор (C-0114).
    var simpleMode: Bool {
        didSet { defaults.set(simpleMode, forKey: StorageKeys.Defaults.chatSimpleMode) }
    }
    /// Ключи чатов в порядке выбора. Архив и закрепы хранятся отдельно.
    private(set) var favorites: [String] {
        didSet { defaults.set(favorites, forKey: StorageKeys.Defaults.chatFavorites) }
    }
    /// Закреплённые чаты: id контакта → когда закреплён (свежие закрепы выше; Ф9c).
    private(set) var pinned: [String: Date]
    /// Чаты в архиве (не в общем списке; Ф9c).
    private(set) var archived: Set<String>
    /// Закреплённые сообщения по id контакта, по порядку закрепа (несколько на чат, C-0056 / ADR-061).
    private(set) var pinnedMessages: [String: [String]]
    /// Удалённые из «По ссылке» звонки (сервер их не стирает — журнал звонков только на iPhone, как в WhatsApp; 16.10).
    private(set) var hiddenCalls: [String]
    /// Журнал звонков на этом iPhone, новые сверху (ADR-051), не больше `maxJournal`.
    private(set) var callJournal: [RecentCall]
    /// Сколько чатов можно закрепить (как в WhatsApp).
    static let maxPinned = 3

    /// Сколько удалённых звонков помнить (сервер отдаёт последние 20 — старые и так не вернутся).
    static let maxHiddenCalls = 100

    /// Самая длинная метка (как у сервера для `label`).
    static let maxLabelLength = 40

    /// Хранилище на `defaults` (тесты и превью передают свой набор).
    init(defaults: UserDefaults) {
        self.defaults = defaults
        labels = Self.savedLabels(in: defaults)
        if defaults === UserDefaults.standard { NotificationNames.mirror(labels: Self.savedLabels(in: defaults)) }
        displayName = defaults.string(forKey: StorageKeys.Defaults.displayName) ?? ""
        myLanguage = defaults.string(forKey: StorageKeys.Defaults.callMyLanguage)
        showsNameInPreview = defaults.object(forKey: StorageKeys.Defaults.callPreviewName) as? Bool ?? true
        callStartsOnSpeaker = defaults.bool(forKey: StorageKeys.Defaults.callStartsOnSpeaker)
        callSpokenHint = defaults.object(forKey: StorageKeys.Defaults.callSpokenHint) as? Bool ?? true
        autoDownloadPhotos = AutoDownloadRule(rawValue: defaults.string(forKey: StorageKeys.Defaults.autoDownloadPhotos) ?? "") ?? .always
        autoDownloadVideos = AutoDownloadRule(rawValue: defaults.string(forKey: StorageKeys.Defaults.autoDownloadVideos) ?? "") ?? .wifi
        autoDownloadDocuments = AutoDownloadRule(rawValue: defaults.string(forKey: StorageKeys.Defaults.autoDownloadDocuments) ?? "") ?? .wifi
        simpleMode = defaults.bool(forKey: StorageKeys.Defaults.chatSimpleMode)
        favorites = defaults.stringArray(forKey: StorageKeys.Defaults.chatFavorites) ?? []
        pinned = (defaults.dictionary(forKey: StorageKeys.Defaults.chatPinned) as? [String: Double] ?? [:])
            .mapValues { Date(timeIntervalSince1970: $0) }
        archived = Set(defaults.stringArray(forKey: StorageKeys.Defaults.chatArchived) ?? [])
        pinnedMessages = Self.storedPins(defaults.dictionary(forKey: StorageKeys.Defaults.chatPinnedMessage))
        hiddenCalls = defaults.stringArray(forKey: StorageKeys.Defaults.hiddenCalls) ?? []
        callJournal = defaults.data(forKey: StorageKeys.Defaults.callJournal)
            .flatMap { try? JSONDecoder().decode([RecentCall].self, from: $0) } ?? []
    }

    /// Сколько звонков хранить в журнале (как Android `CallJournal.LIMIT`).
    static let maxJournal = 200

    /// Поздний вход в комнату заменяет пропущенный после тайм-аута, остальные повторы игнорируем.
    func recordCall(_ call: RecentCall) {
        var journal = callJournal
        if let index = journal.firstIndex(where: { $0.id == call.id }) {
            guard GroupChat.isGroup(call.contactID), journal[index].contactID == call.contactID,
                  journal[index].answeredAt == nil, call.durationSeconds != nil else { return }
            journal.remove(at: index)
        }
        callJournal = Array(([call] + journal).prefix(Self.maxJournal))
        saveJournal()
    }

    /// Стереть звонки контакта (контакт удалён).
    func forgetCalls(contactID: String) {
        guard callJournal.contains(where: { $0.contactID == contactID }) else { return }
        callJournal.removeAll { $0.contactID == contactID }
        saveJournal()
    }

    /// Журнал — в настройки одной JSON-строкой.
    private func saveJournal() {
        defaults.set(try? JSONEncoder().encode(callJournal), forKey: StorageKeys.Defaults.callJournal)
    }

    /// Имя пользователя без пробелов по краям; пусто — `nil` (в приглашение уходит запасное «Пользователь Inly»).
    var trimmedDisplayName: String? {
        let name = Self.clean(displayName)
        return name.isEmpty ? nil : name
    }

    /// Сохранённые метки контактов в `defaults` — без хранилища целиком (App Shortcut читает их в фоне, Ф10).
    nonisolated static func savedLabels(in defaults: UserDefaults) -> [String: String] {
        defaults.dictionary(forKey: StorageKeys.Defaults.contactLabels) as? [String: String] ?? [:]
    }

    /// Имена из телефонной книги для связанных контактов (C-0018, ADR-043): только в памяти.
    private(set) var phoneNames: [String: String] = [:]

    /// Имя контакта: из телефонной книги, если связан, иначе метка; нет — `nil` (экран покажет «Контакт Inly»).
    func label(for contactID: String) -> String? {
        phoneNames[contactID] ?? labels[contactID]
    }

    /// Контакт связан с телефонной книгой — имя правится там.
    func isPhoneLinked(_ contactID: String) -> Bool { phoneNames[contactID] != nil }

    /// Имена из телефонной книги (перечитываются при каждом открытии приложения).
    func setPhoneNames(_ names: [String: String]) {
        guard names != phoneNames else { return }
        phoneNames = names
        // Имя из телефонной книги тоже уходит привязанным устройствам (C-0040: правка в «Контактах» не доходила до десктопа).
        onLabelsChange?()
    }

    /// Задаёт или стирает (пустая строка) метку контакта.
    func setLabel(_ label: String, for contactID: String) {
        // Метка без лишних пробелов и не длиннее предела.
        let clean = Self.clean(label)
        if clean.isEmpty { labels[contactID] = nil } else { labels[contactID] = clean }
        defaults.set(labels, forKey: StorageKeys.Defaults.contactLabels)
    }

    /// Выбор и снятие избранного не меняют положение в обычном списке.
    func setFavorite(_ selected: Bool, for id: String) {
        guard favorites.contains(id) != selected else { return }
        if selected { favorites.append(id) } else { favorites.removeAll { $0 == id } }
    }

    /// После удаления данных забываем локальный выбор и возвращаем обычный список.
    func resetSimpleMode() {
        favorites = []
        simpleMode = false
    }

    /// Закрепляет чат (false — открепляет); false — предел `maxPinned` уже набран.
    @discardableResult
    func setPinned(_ on: Bool, for contactID: String, at date: Date = Date()) -> Bool {
        if on {
            guard pinned[contactID] == nil else { return true }
            guard pinned.count < Self.maxPinned else { return false }
            pinned[contactID] = date
        } else {
            pinned[contactID] = nil
        }
        savePinned()
        return true
    }

    /// Убирает чат в архив (false — возвращает в список); закреплённый в архиве откреплён.
    func setArchived(_ on: Bool, for contactID: String) {
        if on {
            archived.insert(contactID)
            if pinned.removeValue(forKey: contactID) != nil { savePinned() }
        } else {
            archived.remove(contactID)
        }
        defaults.set(archived.sorted(), forKey: StorageKeys.Defaults.chatArchived)
    }

    /// Удалить звонок из «По ссылке» на этом iPhone (помнятся последние `maxHiddenCalls`).
    func hideCall(_ callID: String) {
        guard !hiddenCalls.contains(callID) else { return }
        hiddenCalls = Array((hiddenCalls + [callID]).suffix(Self.maxHiddenCalls))
        defaults.set(hiddenCalls, forKey: StorageKeys.Defaults.hiddenCalls)
    }

    /// Закрепить (`pinned`) или открепить сообщение в чате; новый закреп — в конец, прежние остаются (C-0056).
    func setPinnedMessage(_ messageID: String, pinned: Bool, for contactID: String) {
        // Закрепы чата сейчас.
        let current = pinnedMessages[contactID] ?? []
        guard current.contains(messageID) != pinned else { return }
        // Закрепы чата после изменения.
        let next = pinned ? current + [messageID] : current.filter { $0 != messageID }
        pinnedMessages[contactID] = next.isEmpty ? nil : next
        defaults.set(pinnedMessages, forKey: StorageKeys.Defaults.chatPinnedMessage)
    }

    /// Снять все закрепы сообщений чата.
    func clearPinnedMessages(for contactID: String) {
        guard pinnedMessages.removeValue(forKey: contactID) != nil else { return }
        defaults.set(pinnedMessages, forKey: StorageKeys.Defaults.chatPinnedMessage)
    }

    /// Закрепы из `UserDefaults`: список id; старая запись (одна строка на чат, до C-0056) — список из одного.
    static func storedPins(_ stored: [String: Any]?) -> [String: [String]] {
        (stored ?? [:]).compactMapValues { value in
            if let list = value as? [String] { return list.isEmpty ? nil : list }
            return (value as? String).map { [$0] }
        }
    }

    /// Правило автозагрузки вида вложения (голосовые — всегда).
    func autoDownloadRule(for kind: ChatAttachment.Kind) -> AutoDownloadRule {
        switch kind {
        case .image: return autoDownloadPhotos
        case .video: return autoDownloadVideos
        case .file: return autoDownloadDocuments
        case .voice: return .always
        }
    }

    /// Закреп с сервера (общий): закреплено — добавляется к прежним, откреплено — снимается только он (C-0056).
    func applyServerPin(messageID: String, contactID: String, pinned: Bool) {
        setPinnedMessage(messageID, pinned: pinned, for: contactID)
    }

    /// Записывает закреплённые чаты (секунды Unix — `UserDefaults` хранит `Double`).
    private func savePinned() {
        defaults.set(pinned.mapValues(\.timeIntervalSince1970), forKey: StorageKeys.Defaults.chatPinned)
    }

    /// При выходе из группы убрать быструю ссылку и освободить место для закрепа. История остаётся.
    func removedGroup(_ id: String) {
        let key = GroupChat.key(id)
        setFavorite(false, for: key)
        if pinned.removeValue(forKey: key) != nil { savePinned() }
    }

    /// Забывает метки контактов, которых больше нет на сервере (удалены здесь или на другом устройстве).
    func prune(keeping ids: Set<String>) {
        // Обновление контактов ничего не говорит о членстве в группах.
        func knownChat(_ id: String) -> Bool { GroupChat.isGroup(id) || ids.contains(id) }
        let keptFavorites = favorites.filter(knownChat)
        if keptFavorites != favorites { favorites = keptFavorites }
        // Метки только существующих контактов.
        let kept = labels.filter { ids.contains($0.key) }
        if kept.count != labels.count {
            labels = kept
            defaults.set(labels, forKey: StorageKeys.Defaults.contactLabels)
        }
        // Закрепы и архив — тоже только существующих.
        let keptPins = pinned.filter { knownChat($0.key) }
        if keptPins.count != pinned.count {
            pinned = keptPins
            savePinned()
        }
        let keptPinnedMessages = pinnedMessages.filter { knownChat($0.key) }
        if keptPinnedMessages.count != pinnedMessages.count {
            pinnedMessages = keptPinnedMessages
            defaults.set(pinnedMessages, forKey: StorageKeys.Defaults.chatPinnedMessage)
        }
        let keptArchived = archived.filter(knownChat)
        if keptArchived != archived {
            archived = keptArchived
            defaults.set(archived.sorted(), forKey: StorageKeys.Defaults.chatArchived)
        }
    }

    /// Строка без пробелов по краям, не длиннее `maxLabelLength`.
    static func clean(_ value: String) -> String {
        String(value.trimmingCharacters(in: .whitespacesAndNewlines).prefix(maxLabelLength))
    }
}
