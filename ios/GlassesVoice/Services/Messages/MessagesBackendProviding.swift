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
    /// Изменить конвертами вместо текста (C-0049).
    func editSealed(id: String, envelopes: [E2eEnvelopeOut]) async throws
    /// Удалить своё сообщение у всех.
    func deleteForEveryone(id: String) async throws
    /// Поставить (или снять — nil) реакцию.
    func react(id: String, emoji: String?) async throws
    /// Закрепить или открепить сообщение — общий закреп чата (Ф9c часть 2).
    func pin(id: String, pinned: Bool) async throws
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
}
