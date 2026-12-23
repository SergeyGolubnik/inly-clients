//
//  FakeMessagesBackend.swift
//  Inly · Тесты сообщений
//
//  Что делает: сервер сообщений без сети для тестов: порции ленты по очереди, ответ на отправку (или заданный отказ),
//  запись квитанций, изменений, удалений, реакций и жалоб.
//  Зачем: 2.0-B, Ф9 — MessagesService и ContactChatViewModel проверяются без сети (ADR-0009).
//  Связи: MessagesBackendProviding, MessagesServiceTests, ContactChatViewModelTests, MessagesDurabilityTests.
//

import Foundation
@testable import GlassesVoice

/// Сервер сообщений для тестов.
@MainActor
final class FakeMessagesBackend: MessagesBackendProviding {
    /// Порции ленты по очереди (кончились — пустая порция).
    var pages: [MessageFeedPage] = []
    /// Отказ отправки (nil — принято).
    var sendFailure: MessageFailure?
    /// Отказ изменения / удаления / реакции.
    var actionFailure: MessageFailure?
    /// Отправленные сообщения.
    private(set) var sent: [OutgoingMessage] = []
    /// Квитанции: id, «прочитано».
    private(set) var acks: [(ids: [String], read: Bool)] = []
    /// Изменения: id и текст.
    private(set) var edits: [(id: String, text: String)] = []
    /// Удалённые у всех.
    private(set) var deletions: [String] = []
    /// Реакции: id и эмодзи.
    private(set) var reactions: [(id: String, emoji: String?)] = []
    /// Закрепы.
    private(set) var pins: [(id: String, pinned: Bool)] = []
    /// Загрузки вложений.
    private(set) var uploads: [AttachmentUpload] = []
    /// Принятые части: id → байты по порядку.
    private(set) var parts: [String: [Data]] = [:]
    /// Файлы «на сервере» для скачивания: id → байты.
    var files: [String: Data] = [:]
    /// Подтверждённые получателем вложения.
    private(set) var confirmed: [String] = []
    /// Размер части загрузки.
    var partBytes = 4
    /// Объявленные размеры загрузок по id.
    private var sizes: [String: Int] = [:]
    /// Отказ загрузки вложения (nil — успех).
    var attachmentFailure: MessageFailure?
    /// Запросы ленты: курсоры.
    private(set) var feedCursors: [Int] = []
    /// Вызывается в момент квитанции (проверка: что уже на диске, ERR-0265).
    var onAcknowledge: (() -> Void)?
    /// Вызывается в момент подтверждения «сохранил» вложение (ERR-0265).
    var onConfirm: (() -> Void)?
    /// Вызывается после принятой отправки: тест меняет отказ по ходу очереди (C-0033).
    var onSend: (() -> Void)?
    /// Номер следующего id сервера.
    private var nextID = 1

    /// Отправка: id сервера по порядку или отказ.
    func send(_ message: OutgoingMessage) async throws -> SentMessage {
        sent.append(message)
        if let sendFailure { throw sendFailure }
        onSend?()
        defer { nextID += 1 }
        return SentMessage(id: String(format: "00000000-0000-4000-8000-%012d", nextID), seq: 100 + nextID, deliverAt: message.deliverAt)
    }

    /// Следующая порция ленты.
    func feed(since: Int, limit: Int) async throws -> MessageFeedPage {
        feedCursors.append(since)
        return pages.isEmpty ? MessageFeedPage(items: [], next: since, more: false) : pages.removeFirst()
    }

    /// Квитанции.
    func acknowledge(ids: [String], read: Bool, cursor: Int?) async throws {
        onAcknowledge?()
        acks.append((ids, read))
    }

    /// Изменение.
    func edit(id: String, text: String, contactID: String) async throws {
        if let actionFailure { throw actionFailure }
        edits.append((id, text))
    }

    /// Правка конвертами (C-0049).
    var sealedEdits: [(String, [E2eEnvelopeOut])] = []
    /// Отказ правке по её конвертам; nil — принята.
    var sealedEditFailure: ([E2eEnvelopeOut]) -> MessageFailure? = { _ in nil }
    /// Правка конвертами: помнит последнюю правку — тесты сверяют, что ушло собеседнику.
    func editSealed(id: String, envelopes: [E2eEnvelopeOut]) async throws {
        if let actionFailure { throw actionFailure }
        sealedEdits.append((id, envelopes))
        if let failure = sealedEditFailure(envelopes) { throw failure }
    }

    /// Точки и концы трансляций (C-0118).
    private(set) var locations: [LocationUpdate] = []
    /// Правка трансляции.
    func updateLocation(_ update: LocationUpdate) async throws {
        locations.append(update)
        if let actionFailure { throw actionFailure }
    }

    /// Удаление у всех.
    func deleteForEveryone(id: String) async throws {
        if let actionFailure { throw actionFailure }
        deletions.append(id)
    }

    /// Реакция.
    func react(id: String, emoji: String?) async throws {
        if let actionFailure { throw actionFailure }
        reactions.append((id, emoji))
    }

    /// Закреп.
    func pin(id: String, pinned: Bool) async throws {
        if let actionFailure { throw actionFailure }
        pins.append((id, pinned))
    }

    /// Переносы отложенных (C-0069): id и время (nil — сейчас).
    private(set) var schedules: [(id: String, deliverAt: Date?)] = []

    /// Перенос: то же время; «сейчас» — создано в 1_760_700_000.
    func schedule(id: String, deliverAt: Date?) async throws -> SentMessage {
        if let actionFailure { throw actionFailure }
        schedules.append((id, deliverAt))
        return SentMessage(id: id, seq: 900, createdAt: Date(timeIntervalSince1970: 1_760_700_000), deliverAt: deliverAt)
    }

    /// Загрузка вложения: id по порядку.
    func createAttachment(_ upload: AttachmentUpload) async throws -> AttachmentSlot {
        if let attachmentFailure { throw attachmentFailure }
        uploads.append(upload)
        sizes["att-\(uploads.count)"] = upload.attachment.size
        return AttachmentSlot(id: "att-\(uploads.count)", partBytes: partBytes)
    }

    /// Часть: копится; целиком — когда сумма частей равна объявленному размеру.
    func uploadAttachmentPart(id: String, index: Int, data: Data) async throws -> Bool {
        if let attachmentFailure { throw attachmentFailure }
        parts[id, default: []].append(data)
        return parts[id, default: []].reduce(0) { $0 + $1.count } >= sizes[id, default: 0]
    }

    /// Файл с «сервера».
    func downloadAttachment(id: String) async throws -> Data {
        guard let data = files[id] else { throw MessageFailure.server(code: "attachment_gone", status: 410) }
        return data
    }

    /// Подтверждение.
    func confirmAttachment(id: String) async throws {
        onConfirm?()
        confirmed.append(id)
    }

    /// Канала в тестах нет.
    func channelTicket() async throws -> DeviceChannelTicket { throw MessageFailure.notConfigured }

    /// Конфиденциальность на «сервере».
    var privacyState = MessagePrivacy()
    /// Отказ настроек (nil — принято).
    var privacyFailure: MessageFailure?

    /// Настройки конфиденциальности.
    func privacy() async throws -> MessagePrivacy {
        if let privacyFailure { throw privacyFailure }
        return privacyState
    }

    /// Изменить присланные настройки.
    func setPrivacy(readReceipts: Bool?, lastSeen: Bool?) async throws -> MessagePrivacy {
        if let privacyFailure { throw privacyFailure }
        if let readReceipts { privacyState.readReceipts = readReceipts }
        if let lastSeen { privacyState.lastSeen = lastSeen }
        return privacyState
    }

    /// Запись ленты чужого сообщения (формат фикстуры `messages.feed`).
    static func incoming(id: String, seq: Int, contactID: String, text: String?, edited: Int? = nil,
                         deleted: Bool = false, created: Int = 1_760_500_000) -> MessageFeedItem {
        MessageFeedItem(json: ["id": id, "seq": seq, "contact_id": contactID, "direction": "in", "client_id": NSNull(), "text": Self.json(text),
                               "reply_to": NSNull(), "forwarded": false,
                               "created_at": created, "edited_at": Self.json(edited), "deleted": deleted,
                               "delivered_at": NSNull(), "read_at": NSNull(),
                               "reactions": ["mine": NSNull(), "peer": NSNull()]])!
    }

    /// Запись ленты своего сообщения (без текста): доставлено / прочитано.
    static func outgoing(id: String, clientID: String, seq: Int, contactID: String, delivered: Int? = nil, read: Int? = nil) -> MessageFeedItem {
        MessageFeedItem(json: ["id": id, "seq": seq, "contact_id": contactID, "direction": "out", "client_id": clientID, "text": NSNull(),
                               "created_at": 1_760_500_000, "deleted": false,
                               "delivered_at": Self.json(delivered), "read_at": Self.json(read),
                               "reactions": ["mine": NSNull(), "peer": "👍"]])!
    }

    /// Значение JSON: nil — `null`.
    private static func json(_ value: Any?) -> Any { value ?? NSNull() }
}
