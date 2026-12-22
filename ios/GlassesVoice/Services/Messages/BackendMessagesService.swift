//
//  BackendMessagesService.swift
//  Inly · Сервисы / Сообщения
//
//  Что делает: боевой сервер сообщений поверх BackendSessionClient; клиент создаётся на каждый запрос (адрес и токен
//  могли смениться в Настройках разработчика).
//  Зачем: MessagesService видит только протокол MessagesBackendProviding (фейк в тестах и превью).
//  Связи: MessagesBackendProviding, BackendSessionClient+Messages, AppContainer.
//

import Foundation

/// Боевой сервер сообщений.
@MainActor
final class BackendMessagesService: MessagesBackendProviding {
    /// Клиент сервера на момент запроса (nil — сервер не настроен).
    private let client: () -> BackendSessionClient?

    /// Сервер сообщений над фабрикой клиентов.
    init(client: @escaping () -> BackendSessionClient?) {
        self.client = client
    }

    /// Клиент или отказ «не настроено».
    private func backend() throws -> BackendSessionClient {
        guard let backend = client() else { throw MessageFailure.notConfigured }
        return backend
    }

    /// Отправить.
    func send(_ message: OutgoingMessage) async throws -> SentMessage {
        if message.arrival == true, message.envelopes?.isEmpty != false { throw MessageFailure.rejected }
        return try await backend().sendMessage(message)
    }

    /// Порция ленты.
    func feed(since: Int, limit: Int) async throws -> MessageFeedPage {
        try await backend().messageFeed(since: since, limit: limit)
    }

    /// Квитанции.
    func acknowledge(ids: [String], read: Bool, cursor: Int?) async throws {
        try await backend().acknowledgeMessages(ids: ids, read: read, cursor: cursor)
    }

    /// Изменить.
    func edit(id: String, text: String, contactID: String) async throws {
        try await backend().editMessage(id: id, text: text)
    }

    /// Изменить конвертами.
    func editSealed(id: String, envelopes: [E2eEnvelopeOut]) async throws {
        try await backend().editMessage(id: id, envelopes: envelopes)
    }

    /// Просьба переотправить (C-0064).
    func requestRetry(id: String) async throws -> Bool {
        try await backend().requestMessageRetry(id: id)
    }

    /// Просьбы к этому устройству.
    func retries() async throws -> [E2eRetryRequest] {
        try await backend().messageRetries()
    }

    /// Ответ на просьбу.
    func reseal(id: String, envelopes: [E2eEnvelopeOut], skip: [(to: String, deviceNo: UInt32, memberID: String?)]) async throws {
        try await backend().resealMessage(id: id, envelopes: envelopes, skip: skip)
    }

    /// Удалить у всех.
    func deleteForEveryone(id: String) async throws {
        try await backend().deleteMessageForEveryone(id: id)
    }

    /// Реакция.
    func react(id: String, emoji: String?) async throws {
        try await backend().reactToMessage(id: id, emoji: emoji)
    }

    /// Общий закреп чата.
    func pin(id: String, pinned: Bool) async throws {
        try await backend().pinMessage(id: id, pinned: pinned)
    }

    /// Перенос отложенного (C-0069).
    func schedule(id: String, deliverAt: Date?) async throws -> SentMessage {
        try await backend().scheduleMessage(id: id, deliverAt: deliverAt)
    }

    /// Создать загрузку вложения.
    func createAttachment(_ upload: AttachmentUpload) async throws -> AttachmentSlot {
        try await backend().createAttachment(upload)
    }

    /// Часть вложения.
    func uploadAttachmentPart(id: String, index: Int, data: Data) async throws -> Bool {
        try await backend().uploadAttachmentPart(id: id, index: index, data: data)
    }

    /// Файл вложения.
    func downloadAttachment(id: String) async throws -> Data {
        try await backend().downloadAttachment(id: id)
    }

    /// «Сохранил у себя».
    func confirmAttachment(id: String) async throws {
        try await backend().confirmAttachment(id: id)
    }

    /// Канал устройства.
    func channelTicket() async throws -> DeviceChannelTicket {
        try await backend().deviceChannelTicket()
    }

    /// Конфиденциальность.
    func privacy() async throws -> MessagePrivacy {
        try await backend().messagePrivacy()
    }

    /// Изменить конфиденциальность.
    func setPrivacy(readReceipts: Bool?, lastSeen: Bool?) async throws -> MessagePrivacy {
        try await backend().setMessagePrivacy(readReceipts: readReceipts, lastSeen: lastSeen)
    }
}
