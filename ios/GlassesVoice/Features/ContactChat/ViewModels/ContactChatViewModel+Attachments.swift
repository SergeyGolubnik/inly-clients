//
//  ContactChatViewModel+Attachments.swift
//  Inly · Экран контакта · Модель
//
//  Что делает: вложения в чате: пункты «скрепки» (галерея, камера, документ), лист «Отправить» с подписью и «HD», подготовка и
//  отправка по одному (подпись — у первого), касание вложения — просмотр на весь экран, скачивание или «недоступно»,
//  миниатюры в строках ленты, копия файла для пересылки.
//  Зачем: Ф9b (plans/2026-10-16-attachments.md) — фото, видео и документы «как в WhatsApp».
//  Связи: ContactChatViewModel, ChatMediaContext, AttachmentPreparer, MessagesService+Attachments, PendingAttachment,
//  AttachmentViewerTarget, PickedMovie.
//

import PhotosUI
import SwiftUI
import UIKit

/// Вложения.
extension ContactChatViewModel {
    /// «Скрепка» видна: писать можно, вложения включены на сервере, есть папка файлов.
    var canAttach: Bool { canWrite && (media?.attachmentsAvailable() ?? false) && messages?.store.files != nil }

    /// Подготовка вложений над папкой файлов.
    var preparer: AttachmentPreparer? {
        messages?.store.files.map { AttachmentPreparer(files: $0, maxBytes: media?.maxBytes() ?? BackendFeatures.fallbackAttachmentMaxBytes) }
    }

    // MARK: - Выбор

    /// Галерея.
    func chooseGallery() { photoPickerShown = true }

    /// В уведомлении — «Открыть настройки» (камера запрещена, ERR-0241; кружок — камера и микрофон, C-0054).
    var noticeOpensSettings: Bool { notice == L10n.Chat.attachCameraDenied || notice == L10n.Chat.videoNoteCameraDenied }

    /// «Открыть настройки»: доступ к камере включается только там.
    func openSettings() {
        notice = nil
        CameraAccess.openSettings()
    }

    /// Камера — после проверки доступа: запрещён — подсказка «Настройки» вместо пустой камеры (ERR-0241).
    func chooseCamera() {
        Task {
            if await cameraAccess() { cameraShown = true } else { notice = L10n.Chat.attachCameraDenied }
        }
    }

    /// Документ.
    func chooseDocument() { documentPickerShown = true }

    /// Выбранное в галерее → лист «Отправить».
    func loadPicked() async {
        let items = photoSelection
        guard !items.isEmpty else { return }
        photoSelection = []
        isPreparing = true
        defer { isPreparing = false }
        // Источники по порядку выбора.
        var sources: [AttachmentSource] = []
        for item in items {
            if item.supportedContentTypes.contains(where: { $0.conforms(to: .movie) }) {
                if let movie = try? await item.loadTransferable(type: PickedMovie.self) { sources.append(.video(movie.url)) }
            } else if let data = try? await item.loadTransferable(type: Data.self) {
                sources.append(.photoData(data))
            }
        }
        guard !sources.isEmpty else {
            notice = L10n.Chat.attachFailurePrepare
            return
        }
        pendingAttachment = await pending(for: sources)
    }

    /// Снято камерой: фото.
    func cameraCaptured(image: UIImage) {
        cameraShown = false
        Task { pendingAttachment = await pending(for: [.photo(image)]) }
    }

    /// Снято камерой: видео.
    func cameraCaptured(videoURL: URL) {
        cameraShown = false
        Task { pendingAttachment = await pending(for: [.video(videoURL)]) }
    }

    /// Выбран документ → лист «Отправить».
    func documentPicked(_ result: Result<URL, Error>) {
        guard case .success(let url) = result, let preparer else { return }
        do {
            let attachment = try preparer.document(url)
            pendingAttachment = PendingAttachment(sources: [.prepared(attachment)], preview: nil, title: attachment.name ?? attachment.kindTitle,
                                                  detail: attachment.detailText, allowsHD: false)
        } catch {
            notice = attachmentErrorText(error)
        }
    }

    /// Лист «Отправить»: превью первого и сколько ещё.
    private func pending(for sources: [AttachmentSource]) async -> PendingAttachment {
        // Превью первого источника.
        var preview: UIImage?
        var title = L10n.Chat.attachKindPhoto
        switch sources.first {
        case .photoData(let data): preview = UIImage(data: data).map { AttachmentPreparer.scaled($0, maxSide: AttachmentThumbnails.maxPixels * 2) }
        case .photo(let image): preview = AttachmentPreparer.scaled(image, maxSide: AttachmentThumbnails.maxPixels * 2)
        case .video(let url):
            preview = await AttachmentThumbnails.videoFrame(url)
            title = L10n.Chat.attachKindVideo
        case .prepared, .none: break
        }
        return PendingAttachment(sources: sources, preview: preview, title: title, detail: sources.count > 1 ? "+\(sources.count - 1)" : nil,
                                 allowsHD: true)
    }

    // MARK: - Отправка

    /// «Отправить» из листа: подготовка (HD — по выбору) и отправка по одному; подпись и ответ — у первого.
    func sendPending(caption: String, hd: Bool) {
        guard let pending = pendingAttachment, let preparer, let messages else { return }
        pendingAttachment = nil
        // Ответ — к первому вложению.
        let replyTo = replyingToID
        replyingToID = nil
        Task {
            for (index, source) in pending.sources.enumerated() {
                isPreparing = true
                do {
                    let attachment = try await prepare(source, hd: hd, preparer: preparer)
                    isPreparing = false
                    if let failure = await messages.send(attachment: attachment, caption: index == 0 ? caption : "", to: contactID,
                                                         replyTo: index == 0 ? replyTo : nil) {
                        notice = failure.sendText
                    }
                } catch {
                    isPreparing = false
                    notice = attachmentErrorText(error)
                }
            }
        }
    }

    /// Лист закрыт без отправки: временные файлы удаляются.
    func cancelPending() {
        guard let pending = pendingAttachment else { return }
        pendingAttachment = nil
        for source in pending.sources {
            switch source {
            case .video(let url): try? FileManager.default.removeItem(at: url)
            case .prepared(let attachment): if let name = attachment.localFile { messages?.store.files?.remove(name) }
            case .photo, .photoData: break
            }
        }
    }

    /// Готовое вложение из источника (временное видео удаляется после сжатия).
    private func prepare(_ source: AttachmentSource, hd: Bool, preparer: AttachmentPreparer) async throws -> ChatAttachment {
        switch source {
        case .photoData(let data): return try preparer.photo(data: data, hd: hd)
        case .photo(let image): return try preparer.photo(image, hd: hd)
        case .video(let url):
            defer { try? FileManager.default.removeItem(at: url) }
            return try await preparer.video(url, hd: hd)
        case .prepared(let attachment): return attachment
        }
    }

    /// Подпись отказа подготовки.
    func attachmentErrorText(_ error: Error) -> String {
        if case .tooLarge(let maxBytes) = error as? AttachmentPrepareError { return L10n.Chat.attachFailureTooLarge(maxBytes / 1_048_576) }
        return L10n.Chat.attachFailurePrepare
    }

    // MARK: - Просмотр и скачивание

    /// Касание вложения: открыть (голосовое — слушать), скачать или «недоступно».
    func openAttachment(_ row: ChatMessageRow) async {
        guard let message = messages?.store.message(id: row.id, contactID: contactID), let attachment = message.attachment,
              let files = messages?.store.files else { return }
        if let name = attachment.localFile {
            // Файл на телефоне.
            let url = files.url(for: name)
            switch attachment.kind {
            case .voice: playVoice(row)
            case .image: viewer = AttachmentViewerTarget(id: row.id, url: url, kind: .image, image: UIImage(contentsOfFile: url.path))
            case .video, .file: viewer = AttachmentViewerTarget(id: row.id, url: url, kind: attachment.kind, image: nil)
            }
        } else if attachment.available {
            await messages?.download(messageID: message.id, contactID: contactID)
        } else {
            notice = L10n.Chat.attachGone
        }
    }

    /// Строка ленты с миниатюрой фото или кадра видео.
    func withThumbnail(_ row: ChatMessageRow) -> ChatMessageRow {
        guard let file = row.attachmentFile, let kind = row.attachmentKind, kind == .image || kind == .video else { return row }
        var copy = row
        copy.attachment?.thumbnail = media?.thumbnails.image(for: file, kind: kind)
        return copy
    }

    /// Копия файла вложения для пересылки; nil — вложения нет или файла нет на телефоне.
    func copiedAttachment(of row: ChatMessageRow) -> ChatAttachment? {
        guard let message = messages?.store.message(id: row.id, contactID: contactID), var attachment = message.attachment,
              let name = attachment.localFile, let files = messages?.store.files,
              let copy = try? files.copy(from: files.url(for: name)) else { return nil }
        attachment.localFile = copy
        attachment.serverID = nil
        attachment.available = false
        attachment.transfer = .idle
        attachment.progress = 0
        return attachment
    }
}
