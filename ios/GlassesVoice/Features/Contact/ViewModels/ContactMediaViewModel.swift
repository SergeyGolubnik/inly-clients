//
//  ContactMediaViewModel.swift
//  Inly · Контакт · Модель
//
//  Что делает: «Медиа и файлы» чата: фото и видео (новые сверху) с миниатюрами и документы с голосовыми — только то,
//  что лежит на этом iPhone; касание — просмотр на весь экран.
//  Зачем: Ф9b — «Медиа, ссылки и файлы» в «Инфо» контакта, как в WhatsApp.
//  Связи: ContactMediaSheet, MessagesStore, AttachmentThumbnails, ContactMediaItem, AttachmentViewerTarget.
//

import Observation
import UIKit

/// Модель «Медиа и файлы».
@MainActor
@Observable
final class ContactMediaViewModel {
    /// Контакт.
    let contactID: String
    /// Просмотр на весь экран.
    var viewer: AttachmentViewerTarget?
    /// История сообщений.
    @ObservationIgnored private let store: MessagesStore
    /// Миниатюры.
    @ObservationIgnored private let thumbnails: AttachmentThumbnails?

    /// Модель над историей и миниатюрами.
    init(contactID: String, store: MessagesStore, thumbnails: AttachmentThumbnails?) {
        self.contactID = contactID
        self.store = store
        self.thumbnails = thumbnails
    }

    /// Модель над контейнером приложения.
    convenience init(container: AppContainer, contactID: String) {
        self.init(contactID: contactID, store: container.messages.store, thumbnails: container.thumbnails)
    }

    /// Вложения чата с файлами на телефоне, новые сверху.
    private var items: [ContactMediaItem] {
        guard let files = store.files else { return [] }
        return store.messages(for: contactID).reversed().compactMap { message in
            // Копии фото для альбома (C-0116) — не сообщения чата.
            guard !message.deleted, !message.isGroupData, let attachment = message.attachment, let name = attachment.localFile else { return nil }
            var model = attachment.model
            model.thumbnail = thumbnails?.image(for: name, kind: attachment.kind)
            return ContactMediaItem(id: message.id, url: files.url(for: name), kind: attachment.kind, model: model)
        }
    }

    /// Фото и видео.
    var media: [ContactMediaItem] { items.filter { $0.kind == .image || $0.kind == .video } }

    /// Документы и голосовые.
    var documents: [ContactMediaItem] { items.filter { $0.kind == .file || $0.kind == .voice } }

    /// Пусто.
    var isEmpty: Bool { items.isEmpty }

    /// Открыть на весь экран.
    func open(_ item: ContactMediaItem) {
        viewer = AttachmentViewerTarget(id: item.id, url: item.url, kind: item.kind,
                                        image: item.kind == .image ? UIImage(contentsOfFile: item.url.path) : nil)
    }
}
