//
//  MessagesBackendProviding.swift
//  Inly · Сервисы / Сообщения
//
//  Что делает: что сообщениям нужно от сервера (backend/API.md «Сообщения», «Канал устройства»): отправить, лента,
//  квитанции, изменить, удалить у всех, реакция, перевод за свой счёт, жалоба, подключение канала устройства.
//  Зачем: 2.0-B, Ф9 — MessagesService и ViewModel чата проверяются в тестах с фейком, без сети (ADR-0009).
//  Связи: BackendMessagesService (боевой), StubMessagesBackend (`-stubBackend`, DEBUG), FakeMessagesBackend (тесты),
//  MessagesService.
//

import Foundation

/// Сервер сообщений.
@MainActor
protocol MessagesBackendProviding: AnyObject {
    /// Отправить сообщение (повтор `client_id` — тот же ответ).
    func send(_ message: OutgoingMessage) async throws -> SentMessage
    /// Порция ленты после курсора.
    func feed(since: Int, limit: Int) async throws -> MessageFeedPage
    /// Квитанции: доставлено (и прочитано); `cursor` — курсор ленты, до которого тело можно стереть.
    func acknowledge(ids: [String], read: Bool, cursor: Int?) async throws
    /// Изменить своё сообщение в чате `contactID`.
    func edit(id: String, text: String, contactID: String) async throws
    /// Изменить с упоминаниями группы (C-0052); без шифрования упоминаний нет — обычная правка.
    func edit(id: String, text: String, contactID: String, mentions: [ChatMention]) async throws
    /// Изменить с упоминаниями и превью ссылки (C-0053); без шифрования превью нет — правка с упоминаниями.
    func edit(id: String, text: String, contactID: String, mentions: [ChatMention],
              linkPreview: LinkPreview?, requireSealed: Bool) async throws
    /// Изменить конвертами вместо текста (C-0049).
    func editSealed(id: String, envelopes: [E2eEnvelopeOut]) async throws
    /// Новая точка или конец своей трансляции (C-0118): только в конвертах.
    func updateLocation(_ update: LocationUpdate) async throws
    /// Удалить своё сообщение у всех.
    func deleteForEveryone(id: String) async throws
    /// Поставить (или снять — nil) реакцию.
    func react(id: String, emoji: String?) async throws
    /// Закрепить или открепить сообщение — общий закреп чата (Ф9c часть 2).
    func pin(id: String, pinned: Bool) async throws
    /// Перенести своё отложенное на `deliverAt`; nil — отправить сейчас (C-0069, ADR-076).
    func schedule(id: String, deliverAt: Date?) async throws -> SentMessage
    /// Создать загрузку вложения (Ф9b).
    func createAttachment(_ upload: AttachmentUpload) async throws -> AttachmentSlot
    /// Часть вложения по порядку; true — файл загружен целиком.
    func uploadAttachmentPart(id: String, index: Int, data: Data) async throws -> Bool
    /// Файл вложения.
    func downloadAttachment(id: String) async throws -> Data
    /// «Сохранил у себя» — сервер стирает файл.
    func confirmAttachment(id: String) async throws
    /// Адрес и токен канала устройства.
    func channelTicket() async throws -> DeviceChannelTicket
    /// Отчёты о прочтении и «был(а) в сети» (Ф9c).
    func privacy() async throws -> MessagePrivacy
    /// Меняет присланные настройки конфиденциальности (nil — не трогать).
    func setPrivacy(readReceipts: Bool?, lastSeen: Bool?) async throws -> MessagePrivacy
    /// Просьба переотправить конверт `id` (C-0064); true — принята.
    func requestRetry(id: String) async throws -> Bool
    /// Просьбы переотправить к этому устройству.
    func retries() async throws -> [E2eRetryRequest]
    /// Ответ на просьбу: новые конверты; `skip` — кому переотправить нечем.
    func reseal(id: String, envelopes: [E2eEnvelopeOut], skip: [(to: String, deviceNo: UInt32, memberID: String?)]) async throws
}

// MARK: - Самовосстановление E2E (C-0064)

/// Самовосстановление по умолчанию выключено: фейки тестов и заглушка сервера его не знают.
extension MessagesBackendProviding {
    /// Конверт `id` не расшифровался — попросить отправителя переотправить; true — запрос принят. По умолчанию — нет.
    func requestRetry(id: String) async throws -> Bool { false }

    /// Просьбы переотправить к этому устройству; по умолчанию — нет.
    func retries() async throws -> [E2eRetryRequest] { [] }

    /// Ответ на просьбу: новые конверты; `skip` — переотправить нечем. По умолчанию — ничего.
    func reseal(id: String, envelopes: [E2eEnvelopeOut], skip: [(to: String, deviceNo: UInt32, memberID: String?)]) async throws {}

    /// Перенос отложенного (C-0069); фейки и заглушка сервера его не знают.
    func schedule(id: String, deliverAt: Date?) async throws -> SentMessage { throw MessageFailure.notConfigured }
}

/// Правка без шифрования: упоминания не уходят (они живут только в шифрованном содержимом группы).
extension MessagesBackendProviding {
    /// Нет конвертов для передачи разметки.
    func edit(id: String, text: String, contactID: String, mentions: [ChatMention]) async throws {
        try await edit(id: id, text: text, contactID: contactID)
    }

    /// Транспорт без шифрования координаты не отправляет.
    func updateLocation(_ update: LocationUpdate) async throws { throw MessageFailure.rejected }

    /// Транспорт без шифрования не может править быструю фразу.
    func edit(id: String, text: String, contactID: String, mentions: [ChatMention],
              linkPreview: LinkPreview?, requireSealed: Bool) async throws {
        guard !requireSealed else { throw MessageFailure.rejected }
        try await edit(id: id, text: text, contactID: contactID, mentions: mentions)
    }
}
