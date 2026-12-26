//
//  MessagesService+Attachments.swift
//  Inly · Сервисы / Сообщения
//
//  Что делает: вложения в сервисе сообщений: загрузка своего файла частями с прогрессом (перед отправкой сообщения),
//  скачивание чужого с подтверждением «сохранил» (сервер стирает файл), автозагрузка входящих по правилу «Данных и
//  хранилища».
//  Зачем: Ф9b (plans/2026-10-16-attachments.md): файл — только на телефонах собеседников, на сервере — до доставки.
//  Связи: MessagesService, MessagesService+Actions (`deliver`), MessagesBackendProviding, AttachmentFiles, ChatAttachment.
//

import Foundation
import UniformTypeIdentifiers

/// Вложения.
extension MessagesService {
    /// Загружает файл вложения своего сообщения частями; id на сервере. Уже загруженный (повтор после сбоя самого
    /// сообщения) второй раз не грузится.
    func uploadAttachment(clientID: String, contactID: String) async throws -> String {
        guard let message = store.message(id: clientID, contactID: contactID), let attachment = message.attachment,
              let name = attachment.localFile, let files = store.files else { throw MessageFailure.server(code: Self.attachmentMissing, status: 0) }
        if let id = attachment.serverID, attachment.available { return id }
        guard FileManager.default.fileExists(atPath: files.url(for: name).path) else {
            throw MessageFailure.server(code: Self.attachmentMissing, status: 0)
        }
        // Файл целиком (до 25 МБ) и место на сервере.
        let data = try Data(contentsOf: files.url(for: name))
        let slot = try await backend.createAttachment(AttachmentUpload(contactID: contactID, attachment: attachment))
        store.update(id: clientID, contactID: contactID) {
            $0.attachment?.transfer = .uploading
            $0.attachment?.progress = 0
        }
        // Части по порядку.
        var offset = 0
        var index = 0
        var complete = false
        while offset < data.count {
            let end = min(offset + slot.partBytes, data.count)
            complete = try await backend.uploadAttachmentPart(id: slot.id, index: index, data: data.subdata(in: offset..<end))
            offset = end
            index += 1
            // Доля загрузки.
            let progress = Double(offset) / Double(max(1, data.count))
            store.update(id: clientID, contactID: contactID) { $0.attachment?.progress = progress }
        }
        guard complete else { throw MessageFailure.server(code: "attachment_incomplete", status: 0) }
        store.update(id: clientID, contactID: contactID) {
            $0.attachment?.serverID = slot.id
            $0.attachment?.available = true
            $0.attachment?.transfer = .idle
        }
        log.note(.talk, "вложения: загружено (\(attachment.kind.rawValue), \(data.count / 1024) КБ, частей \(index))")
        return slot.id
    }

    /// Скачивает чужое вложение, кладёт файл в папку и подтверждает серверу «сохранил» (там файл стирается).
    func download(messageID: String, contactID: String) async {
        guard let message = store.message(id: messageID, contactID: contactID), let attachment = message.attachment, !attachment.isLocal,
              attachment.transfer == .idle, attachment.available, let id = attachment.serverID, let files = store.files else { return }
        store.update(id: messageID, contactID: contactID) {
            $0.attachment?.transfer = .downloading
            $0.attachment?.progress = 0
        }
        do {
            let data = try await backend.downloadAttachment(id: id)
            let name = try files.write(data, extension: Self.fileExtension(mime: attachment.mime, name: attachment.name),
                                       fileName: attachment.kind == .file ? attachment.name : nil)
            store.update(id: messageID, contactID: contactID) {
                $0.attachment?.localFile = name
                $0.attachment?.transfer = .idle
                $0.attachment?.progress = 1
            }
            log.note(.talk, "вложения: скачано (\(attachment.kind.rawValue), \(data.count / 1024) КБ)")
            // Сначала ссылка на файл — в историю на диске, потом «сохранил»: по подтверждению сервер стирает файл
            // (владелец 19.10, ERR-0265: картинка оставалась «Файл недоступен»).
            store.flush()
            try? await backend.confirmAttachment(id: id)
            store.update(id: messageID, contactID: contactID) { $0.attachment?.available = false }
        } catch {
            let failure = MessageFailure(error)
            store.update(id: messageID, contactID: contactID) {
                $0.attachment?.transfer = .idle
                if failure.code == "attachment_gone" || failure == .notFound { $0.attachment?.available = false }
            }
            log.note(.talk, "вложения: не скачано (\(failure.code))")
        }
    }

    /// Автозагрузка новых входящих по правилу «Данных и хранилища» (фото и голосовые — всегда, видео и документы — по Wi‑Fi).
    func autoDownload(_ fresh: [ChatMessage]) {
        for message in fresh {
            guard let attachment = message.attachment, attachment.available,
                  // Свой стикер (C-0126) мал и без картинки бесполезен: качается всегда.
                  attachment.stickerEmoji != nil || shouldAutoDownload(attachment.kind), !isSpareCopy(message) else { continue }
            Task { await download(messageID: message.id, contactID: message.contactID) }
        }
    }

    /// Расширение файла: документ — из имени, иначе по MIME-типу.
    static func fileExtension(mime: String, name: String?) -> String {
        if let name, !(name as NSString).pathExtension.isEmpty { return (name as NSString).pathExtension }
        return UTType(mimeType: mime)?.preferredFilenameExtension ?? "bin"
    }
}
