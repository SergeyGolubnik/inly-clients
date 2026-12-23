//
//  MessagesStore.swift
//  Inly · Сервисы / Сообщения
//
//  Что делает: история чатов на телефоне (файл в Application Support): сообщения по контактам, курсор ленты сервера,
//  черновики; слияние ленты, непрочитанные, последнее сообщение для строки чата.
//  Снимок в памяти — здесь, на диске — хранилище (`HistoryStorage`, SQLite через GRDB, ADR-046).
//  Запись на диск — с задержкой (несколько изменений подряд — одна запись); перед квитанциями серверу — сразу (`flush`,
//  ERR-0265); нечитаемый прежний файл истории откладывается в сторону хранилищем, а не затирается (владелец 19.10:
//  «всё сохранялось»).
//  Зачем: 2.0-B, Ф9 — сервер хранит тело только до доставки (ADR-0027, 11b), значит, история — только здесь; ADR-0016
//  (память разговоров) не трогаем: сообщения в неё не попадают никогда.
//  Связи: MessagesArchive, ChatMessage(+Feed), MessageFeedItem, MessagesService, AppContainer; MessagesStoreTests.
//

import Foundation
import Observation

/// История сообщений на телефоне.
@MainActor
@Observable
final class MessagesStore {
    /// Снимок истории в памяти.
    private(set) var archive: MessagesArchive

    /// Хранилище истории (SQLite в папке прежнего JSON); nil — только в памяти (превью, тесты без диска).
    @ObservationIgnored private let storage: (any HistoryStorage)?
    /// Файлы вложений (Ф9b): удаляются вместе с сообщениями; nil — без файлов (превью, тесты).
    @ObservationIgnored let files: AttachmentFiles?
    /// Отложенная запись.
    @ObservationIgnored private var saveTask: Task<Void, Never>?
    /// Данные аккаунта стёрты: трансляции геопозиции больше некому вести (C-0118).
    @ObservationIgnored var onErased: (() -> Void)?
    /// Журнал.
    @ObservationIgnored private let log = AppLog.shared
    /// Хранилище не отдало историю (переезд не прошёл, база не открылась): запись запрещена, чтобы пустой снимок
    /// не стал правдой; история оживёт на следующем запуске.
    @ObservationIgnored private var readOnly = false

    /// История из хранилища в папке прежнего файла `fileURL` (читает сразу; сбой — пустая история и запрет записи).
    init(fileURL: URL?, files: AttachmentFiles? = nil) {
        self.files = files
        archive = MessagesArchive()
        // База живёт рядом с прежним файлом: путь `fileURL` остаётся точкой входа (ADR-046).
        var opened: SQLiteHistoryStorage?
        if let fileURL {
            do {
                opened = try SQLiteHistoryStorage(legacyJSON: fileURL)
            } catch {
                AppLog.shared.note(.error, "сообщения: база истории не открылась — \(error.localizedDescription)")
            }
        }
        storage = opened
        if let opened { load(from: opened) }
    }

    /// История из готового хранилища (тесты, стенды).
    init(storage: (any HistoryStorage)?, files: AttachmentFiles? = nil) {
        self.files = files
        self.storage = storage
        archive = MessagesArchive()
        guard let storage else { return }
        load(from: storage)
    }

    /// Берёт снимок у хранилища; не отдало — история пустая и запись запрещена до перезапуска.
    private func load(from storage: any HistoryStorage) {
        guard let loaded = storage.load() else {
            readOnly = true
            log.note(.error, "сообщения: история не прочиталась — запись отключена до перезапуска")
            return
        }
        archive = loaded
        // Если приложение закрылось между записью и ответом, повтор с тем же client_id безопасен.
        for (chat, rows) in loaded.chats {
            for (index, row) in rows.enumerated() where (row.isGroupData || row.sealedOnly) && row.outgoing && row.delivery == .sending {
                archive.chats[chat]?[index].delivery = .failed
                archive.chats[chat]?[index].failureCode = "network"
            }
        }
    }

    /// Файл истории по умолчанию: Application Support/Messages/history.json.
    static func defaultFileURL() -> URL? {
        guard let base = FileManager.default.urls(for: .applicationSupportDirectory, in: .userDomainMask).first else { return nil }
        return base.appendingPathComponent("Messages", isDirectory: true).appendingPathComponent("history.json")
    }

    // MARK: - Чтение

    /// Сообщения чата по времени (старые сверху).
    func messages(for contactID: String) -> [ChatMessage] {
        archive.chats[contactID] ?? []
    }

    /// Последнее сообщение чата.
    func lastMessage(for contactID: String) -> ChatMessage? {
        // Отложенное (C-0069) до отправки в списке чатов не всплывает.
        archive.chats[contactID]?.last { !$0.isUnsent }
    }

    /// Непрочитанные чужие сообщения чата.
    func unreadCount(for contactID: String) -> Int {
        archive.chats[contactID]?.reduce(0) { $0 + ($1.isUnread ? 1 : 0) } ?? 0
    }

    /// Сообщение по id или `client_id`.
    func message(id: String, contactID: String) -> ChatMessage? {
        archive.chats[contactID]?.first { $0.id == id || $0.clientID == id }
    }

    /// Курсор ленты сервера.
    var cursor: Int { archive.cursor }

    /// Черновик чата.
    func draft(for contactID: String) -> String {
        archive.drafts[contactID] ?? ""
    }

    // MARK: - Запись

    /// Добавляет своё сообщение (до ответа сервера).
    func insert(_ message: ChatMessage) {
        archive.chats[message.contactID, default: []].append(message)
        trim(message.contactID)
        scheduleSave()
    }

    /// Голоса, пришедшие раньше своего опроса, по чатам (C-0070).
    private var waitingVotes: [String: [PollAction]] = [:]

    /// Меняет сообщение по id или `client_id`; false — такого нет.
    @discardableResult
    func update(id: String, contactID: String, _ change: (inout ChatMessage) -> Void) -> Bool {
        guard let index = archive.chats[contactID]?.firstIndex(where: { $0.id == id || $0.clientID == id }) else { return false }
        change(&archive.chats[contactID]![index])
        scheduleSave()
        return true
    }

    /// Сливает записи ленты; возвращает новые чужие сообщения (для квитанций). Курсор — `next`.
    @discardableResult
    func apply(_ items: [MessageFeedItem], next: Int) -> [ChatMessage] {
        var copies: [ChatMessage] = []
        return apply(items, next: next, copies: &copies)
    }

    /// То же; свои с другого моего устройства с телом или вложением (C-0042) — в `copies`: по ним квитанция и загрузка файла.
    func apply(_ items: [MessageFeedItem], next: Int, copies: inout [ChatMessage]) -> [ChatMessage] {
        var dropped: [String] = []
        return apply(items, next: next, copies: &copies, now: nil, dropped: &dropped)
    }

    /// То же; новые, но уже истёкшие к `now` и неизвестные сервисные (C-0068) в историю не попадают — их id уходят
    /// в `dropped` (квитанция всё равно нужна).
    func apply(_ items: [MessageFeedItem], next: Int, copies: inout [ChatMessage], now: Date?,
               dropped: inout [String]) -> [ChatMessage] {
        // Новые чужие сообщения этой порции.
        var fresh: [ChatMessage] = []
        // Голоса и закрытия опросов (C-0070) строк не дают — применяются к опросам после слияния.
        var votes: [String: [PollAction]] = [:]
        for item in items {
            guard let contactID = item.contactID else { continue }
            if let action = item.pollAction {
                votes[contactID, default: []].append(action)
                dropped.append(item.id)
                continue
            }
            // Своё ищется по client_id (до ответа сервера его id — client_id), чужое — по id.
            let match = archive.chats[contactID]?.firstIndex { $0.id == item.id || (item.clientID != nil && $0.clientID == item.clientID) }
            if let match {
                // Файл вложения до изменения: «удалено у всех» его убирает.
                let oldFile = archive.chats[contactID]![match].attachment?.localFile
                archive.chats[contactID]![match].apply(item)
                if let oldFile, archive.chats[contactID]![match].attachment?.localFile == nil { files?.remove(oldFile) }
                // Правка своего с другого моего устройства пришла с телом — квитанция.
                if item.outgoing, item.text != nil || item.isGroupData { copies.append(archive.chats[contactID]![match]) }
            } else if item.skipped || (item.expiresAt.flatMap { at in now.map { at <= $0 } } ?? false) {
                // Неизвестное сервисное или исчезающее, истёкшее до прихода (C-0068): мимо истории, квитанция — да.
                dropped.append(item.id)
            } else {
                // Новое сообщение; своё с другого моего устройства — с телом или вложением (C-0042), пустое не показываем.
                guard !item.outgoing || item.hasBody else { continue }
                let message = ChatMessage(item: item, contactID: contactID)
                archive.chats[contactID, default: []].append(message)
                if !message.outgoing { fresh.append(message) } else { copies.append(message) }
                trim(contactID)
            }
        }
        for contactID in Set(items.compactMap(\.contactID)) {
            archive.chats[contactID]?.sort { $0.createdAt < $1.createdAt }
            applyPolls(contactID, votes[contactID] ?? [])
            compactGroupData(contactID)
        }
        archive.cursor = max(archive.cursor, next)
        scheduleSave()
        return fresh
    }

    /// Свой голос или закрытие (C-0070) — сразу в опрос чата, не дожидаясь ленты.
    func applyPoll(contactID: String, _ action: PollAction) {
        applyPolls(contactID, [action])
        scheduleSave()
    }

    /// Голоса чата `contactID` и ждавшие своего опроса (не расшифрован, ещё не в ленте; живут до перезапуска)
    /// (groups.md § «Опросы»): голос — последний по времени сервера; закрыть может только автор опроса; закрытый,
    /// удалённый и отложенный не меняются.
    private func applyPolls(_ contactID: String, _ actions: [PollAction]) {
        let queue = (waitingVotes.removeValue(forKey: contactID) ?? []) + actions
        guard !queue.isEmpty else { return }
        var waiting: [PollAction] = []
        for action in queue {
            guard let index = archive.chats[contactID]?.firstIndex(where: { $0.id == action.pollID }) else {
                waiting.append(action)
                continue
            }
            let target = archive.chats[contactID]![index]
            guard let poll = target.poll else {
                if !target.deleted { waiting.append(action) }
                continue
            }
            guard !target.deleted, !target.isUnsent else { continue }
            if let ballot = action.ballot {
                archive.chats[contactID]![index].poll = poll.voted(action.memberID, ballot)
            } else if action.memberID == target.senderMemberID || (target.senderMemberID == nil && target.outgoing) {
                // Закрыть может только автор; свой опрос до ленты — ещё без `sender_member_id`.
                archive.chats[contactID]![index].poll?.closed = true
            }
        }
        if !waiting.isEmpty { waitingVotes[contactID] = waiting }
    }

    /// Удаляет сообщение только у себя.
    func remove(id: String, contactID: String) {
        removeFiles(of: archive.chats[contactID]?.filter { $0.id == id || $0.clientID == id } ?? [])
        archive.chats[contactID]?.removeAll { $0.id == id || $0.clientID == id }
        scheduleSave()
    }

    /// Очищает чат (контакт удалён или «Очистить чат»); `keepTimer` — последняя строка таймера исчезающих остаётся:
    /// по ней личный чат знает свой таймер (C-0068).
    func clear(contactID: String, keepTimer: Bool = true) {
        let timer = keepTimer ? archive.chats[contactID]?.last(where: \.isService).flatMap { $0.disappearSet != 0 ? $0 : nil } : nil
        removeFiles(of: archive.chats[contactID] ?? [])
        archive.chats[contactID] = timer.map { [$0] }
        archive.drafts[contactID] = nil
        scheduleSave()
    }

    /// Отмечает чужие сообщения чата прочитанными; возвращает их id (для квитанции).
    func markRead(contactID: String, at date: Date = Date()) -> [String] {
        guard var chat = archive.chats[contactID] else { return [] }
        // Id прочитанных сейчас.
        var ids: [String] = []
        for index in chat.indices where chat[index].isUnread {
            chat[index].readAt = date
            ids.append(chat[index].id)
        }
        guard !ids.isEmpty else { return [] }
        archive.chats[contactID] = chat
        scheduleSave()
        return ids
    }

    /// Сохраняет черновик (пустой — удаляет).
    func setDraft(_ text: String, for contactID: String) {
        let trimmed = text.trimmingCharacters(in: .whitespacesAndNewlines)
        guard archive.drafts[contactID] != (trimmed.isEmpty ? nil : text) else { return }
        archive.drafts[contactID] = trimmed.isEmpty ? nil : text
        scheduleSave()
    }

    /// Оставляет только чаты этих контактов (остальные контакты удалены).
    func prune(keeping contactIDs: Set<String>) {
        let stale = Set(archive.chats.keys).subtracting(contactIDs)
        guard !stale.isEmpty else { return }
        for contactID in stale { clear(contactID: contactID, keepTimer: false) }
    }

    /// Сливает историю из пакета (перенос на новый телефон, копия в облаке; C-0065): добавляет сообщения, которых нет
    /// по `id` и `client_id`; уже пришедшие лентой без тела получают тело из пакета (C-0066); порядок — по времени.
    /// Истёкшие к `now` исчезающие (C-0068) не берутся, их уже записанные файлы удаляются.
    func importHistory(_ chats: [String: [ChatMessage]], now: Date = Date()) {
        for (contactID, incoming) in chats {
            var list = archive.chats[contactID] ?? []
            var changed = false
            for copy in incoming {
                if copy.isExpired(now) {
                    if list.allSatisfy({ $0.attachment?.localFile != copy.attachment?.localFile }) { removeFiles(of: [copy]) }
                    continue
                }
                if let index = list.firstIndex(where: { $0.id == copy.id || (copy.clientID != nil && $0.clientID == copy.clientID) }) {
                    if let filled = list[index].filled(from: copy) {
                        list[index] = filled
                        changed = true
                    }
                } else {
                    list.append(copy)
                    changed = true
                }
            }
            guard changed else { continue }
            archive.chats[contactID] = list.sorted { $0.createdAt < $1.createdAt }
            compactGroupData(contactID)
        }
        scheduleSave()
    }

    /// Стирает сообщения, истёкшие к `now`, целиком: строку и файл вложения (C-0068). Возвращает id стёртых по чатам —
    /// для снятия закрепа.
    func purgeExpired(now: Date) -> [String: [String]] {
        var gone: [String: [String]] = [:]
        for (contactID, list) in archive.chats {
            let expired = list.filter { $0.isExpired(now) }
            guard !expired.isEmpty else { continue }
            removeFiles(of: expired)
            archive.chats[contactID] = list.filter { !$0.isExpired(now) }
            gone[contactID] = expired.map(\.id)
        }
        if !gone.isEmpty { scheduleSave() }
        return gone
    }

    /// Всё стереть («Удалить мои данные»).
    func eraseAll() {
        archive = MessagesArchive()
        scheduleSave()
        onErased?()
    }

    /// Записывает файл сейчас (уход в фон, тесты).
    func flush() {
        saveTask?.cancel()
        saveTask = nil
        write()
    }

    // MARK: - Внутреннее

    /// После подтверждения удаления сохраняем метку и очередь, но стираем прежние названия.
    func compactGroupData(_ contactID: String) {
        guard GroupChat.isGroup(contactID), let rows = archive.chats[contactID] else { return }
        let removed = Set(rows.compactMap { row -> String? in
            guard row.delivery == .sent, !row.deleted, row.removesGroupData else { return nil }
            return row.groupDataID
        })
        if !removed.isEmpty {
            archive.chats[contactID]?.removeAll { row in
                guard let id = row.groupDataID, !row.removesGroupData, row.delivery == .sent else { return false }
                return removed.contains(id)
            }
        }
        dropStaleCopies(contactID)
    }

    /// Копии фото, которых больше нет ни в одном альбоме, уходят вместе с файлами (C-0116).
    private func dropStaleCopies(_ contactID: String) {
        let rows = archive.chats[contactID] ?? []
        let stale = GroupAlbums.staleCopies(rows)
        guard !stale.isEmpty else { return }
        removeFiles(of: rows.filter { stale.contains($0.id) })
        archive.chats[contactID]?.removeAll { stale.contains($0.id) }
    }

    /// Лимит ленты не должен вытеснить создание покупки и события или удалить сообщения из-за правок списка.
    private func trim(_ contactID: String) {
        guard let rows = archive.chats[contactID], rows.count > MessagesTuning.maxMessagesPerChat else { return }
        let feed = rows.filter { !$0.isGroupData }
        guard feed.count > MessagesTuning.maxMessagesPerChat else { return }
        // Фото из альбома остаётся, даже если оно старше предела (ADR-107).
        let album = GroupAlbums.photoIDs(rows)
        let gone = Array(feed.filter { !album.contains($0.id) }.prefix(feed.count - MessagesTuning.maxMessagesPerChat))
        removeFiles(of: gone)
        let ids = Set(gone.map(\.id))
        archive.chats[contactID]?.removeAll { ids.contains($0.id) }
    }

    /// Удаляет файлы вложений этих сообщений.
    private func removeFiles(of messages: [ChatMessage]) {
        for name in messages.compactMap({ $0.attachment?.localFile }) { files?.remove(name) }
    }

    /// Все файлы вложений удалены («Данные и хранилище» → «Очистить»): у сообщений остаётся пузырь без файла.
    func forgetLocalFiles() {
        for contactID in archive.chats.keys {
            for index in archive.chats[contactID]!.indices where archive.chats[contactID]![index].attachment?.localFile != nil {
                archive.chats[contactID]![index].attachment?.localFile = nil
            }
        }
        files?.removeAll()
        scheduleSave()
    }

    /// Запись через `MessagesTuning.saveDelay` (несколько изменений подряд — одна запись).
    private func scheduleSave() {
        guard storage != nil else { return }
        saveTask?.cancel()
        saveTask = Task { @MainActor [weak self] in
            try? await Task.sleep(nanoseconds: UInt64(MessagesTuning.saveDelay * 1_000_000_000))
            guard !Task.isCancelled else { return }
            self?.write()
        }
    }

    /// Пишет снимок в хранилище (одна транзакция, только изменившиеся чаты).
    private func write() {
        guard let storage else { return }
        guard !readOnly else {
            log.note(.error, "сообщения: история не сохраняется — хранилище без снимка, запись отключена")
            return
        }
        do {
            try storage.save(archive)
        } catch {
            log.note(.error, "сообщения: история не записалась — \(error.localizedDescription)")
        }
    }
}

/// Признак непрочитанного.
extension ChatMessage {
    /// Чужое, не удалённое и ещё не прочитанное мной; сервисная строка таймера непрочитанной не бывает.
    var isUnread: Bool { !outgoing && !deleted && readAt == nil && !isService && !isGroupData }
}
