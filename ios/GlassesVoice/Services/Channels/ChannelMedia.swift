//
//  ChannelMedia.swift
//  Inly · Каналы
//
//  Что делает: вложение поста канала (C-0073 Ф5.1): загрузка файла частями как вложения группы (`group_id`, шифр и ключ
//  в Keychain — SealedMessagesBackend), скачивание и расшифровка один раз в папку `channel_media`.
//  Зачем: `send(attachmentID:)` ждёт уже загруженный файл; лента показывает фото поста с диска.
//  Связи: ChannelService, MessagesBackendProviding (createAttachment/uploadAttachmentPart/downloadAttachment);
//  как uploadAttachment/media в ChannelService.kt на Android.
//

import Foundation

/// Сервер вложений для постов канала (подмножество сервера сообщений; в тестах — фейк).
protocol ChannelAttachmentsBackend: AnyObject {
    func createAttachment(_ upload: AttachmentUpload) async throws -> AttachmentSlot
    func uploadAttachmentPart(id: String, index: Int, data: Data) async throws -> Bool
    func downloadAttachment(id: String) async throws -> Data
}

/// Мост к серверу сообщений приложения (шифрованному).
final class MessagesChannelAttachments: ChannelAttachmentsBackend {
    private let inner: any MessagesBackendProviding

    init(_ inner: any MessagesBackendProviding) { self.inner = inner }

    func createAttachment(_ upload: AttachmentUpload) async throws -> AttachmentSlot { try await inner.createAttachment(upload) }

    func uploadAttachmentPart(id: String, index: Int, data: Data) async throws -> Bool {
        try await inner.uploadAttachmentPart(id: id, index: index, data: data)
    }

    func downloadAttachment(id: String) async throws -> Data { try await inner.downloadAttachment(id: id) }
}

extension ChannelService {
    /// Папка расшифрованных вложений постов.
    static func defaultMediaDirectory() -> URL? {
        FileManager.default.urls(for: .applicationSupportDirectory, in: .userDomainMask).first?.appendingPathComponent("channel_media")
    }

    /// Загружает файл вложения поста канала; итог — id для `send(attachmentID:)`. Фото — `image/…`, прочее — файл.
    func uploadAttachment(_ groupID: String, file: URL, mime: String, name: String? = nil,
                          width: Int? = nil, height: Int? = nil) async throws -> String {
        guard let server = attachments else { throw GroupFailure.other }
        let data = try Data(contentsOf: file)
        let kind: ChatAttachment.Kind = mime.hasPrefix("image/") ? .image : .file
        let plain = ChatAttachment(kind: kind, mime: mime, name: name, size: data.count, durationMs: nil,
                                   width: width, height: height)
        let slot = try await server.createAttachment(AttachmentUpload(contactID: GroupChat.key(groupID), attachment: plain))
        var offset = 0
        var index = 0
        var complete = false
        while offset < data.count {
            let end = min(offset + slot.partBytes, data.count)
            complete = try await server.uploadAttachmentPart(id: slot.id, index: index, data: data.subdata(in: offset..<end))
            offset = end
            index += 1
        }
        guard complete else { throw GroupFailure.other }
        return slot.id
    }

    /// Файл вложения поста на устройстве: скачан и расшифрован один раз (ключ пришёл с постом), дальше — с диска.
    /// `nil` — не скачалось или ключа нет.
    func media(_ attachmentID: String) async -> URL? {
        let id = attachmentID.lowercased()
        guard id.range(of: "^[0-9a-f-]{8,64}$", options: .regularExpression) != nil, let dir = mediaDirectory else { return nil }
        let cached = dir.appendingPathComponent(id)
        if FileManager.default.fileExists(atPath: cached.path) { return cached }
        guard let server = attachments, hasAttachmentKey(id),
              let data = try? await server.downloadAttachment(id: id) else { return nil }
        do {
            try FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true)
            try data.write(to: cached, options: [.atomic, .completeFileProtectionUntilFirstUserAuthentication])
            return cached
        } catch {
            return nil
        }
    }
}
