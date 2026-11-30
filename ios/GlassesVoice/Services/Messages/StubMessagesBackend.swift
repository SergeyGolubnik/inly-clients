//
//  StubMessagesBackend.swift
//  Inly · Сервисы / Сообщения (DEBUG)
//
//  Что делает: сервер сообщений без сети для `-stubBackend`: пустая лента, отправка и перевод отвечают «нет сети»,
//  канала устройства нет.
//  Зачем: UI-тесты, снимки RTL и скриншоты не ходят в прод (как StubCommunicationBackend, Ф6).
//  Связи: MessagesBackendProviding, AppContainer (`-stubBackend`).
//

#if DEBUG
import Foundation

/// Сервер сообщений без сети (DEBUG).
final class StubMessagesBackend: MessagesBackendProviding {
    /// Отправка без сервера невозможна.
    func send(_ message: OutgoingMessage) async throws -> SentMessage { throw MessageFailure.network("stub") }

    /// Лента пуста.
    func feed(since: Int, limit: Int) async throws -> MessageFeedPage { MessageFeedPage(items: [], next: since, more: false) }

    /// Квитанции — ничего не делают.
    func acknowledge(ids: [String], read: Bool, cursor: Int?) async throws {}

    /// Изменение без сервера невозможно.
    func edit(id: String, text: String, contactID: String) async throws { throw MessageFailure.network("stub") }
    /// Правка готовыми конвертами без сервера невозможна.
    func editSealed(id: String, envelopes: [E2eEnvelopeOut]) async throws { throw MessageFailure.network("stub") }

    /// Удаление без сервера невозможно.
    func deleteForEveryone(id: String) async throws { throw MessageFailure.network("stub") }

    /// Реакция — ничего не делает.
    func react(id: String, emoji: String?) async throws {}
    /// Закреп — без сервера.
    func pin(id: String, pinned: Bool) async throws {}
    /// Вложения без сервера невозможны.
    func createAttachment(_ upload: AttachmentUpload) async throws -> AttachmentSlot { throw MessageFailure.network("stub") }
    /// Части — без сервера.
    func uploadAttachmentPart(id: String, index: Int, data: Data) async throws -> Bool { throw MessageFailure.network("stub") }
    /// Скачивание — без сервера.
    func downloadAttachment(id: String) async throws -> Data { throw MessageFailure.network("stub") }
    /// Подтверждение — без сервера.
    func confirmAttachment(id: String) async throws {}

    /// Канала устройства нет.
    func channelTicket() async throws -> DeviceChannelTicket { throw MessageFailure.notConfigured }

    /// Настройки без сервера — по умолчанию (всё видно).
    func privacy() async throws -> MessagePrivacy { MessagePrivacy() }

    /// Изменение без сервера — как будто принято.
    func setPrivacy(readReceipts: Bool?, lastSeen: Bool?) async throws -> MessagePrivacy {
        MessagePrivacy(readReceipts: readReceipts ?? true, lastSeen: lastSeen ?? true)
    }
}
#endif
