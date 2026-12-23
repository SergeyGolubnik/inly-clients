//
//  ContactChatViewModel+Albums.swift
//  Inly · Экран контакта · Модель
//
//  Что делает: открывает альбомы текущей группы, отправляет изменения, скачивает фото и показывает их новичкам.
//  Зачем: при выходе из группы нельзя продолжать правки, даже если лист уже открыт.
//  Связи: ChatAlbumsSheet, GroupAlbums, MessagesService+Albums (C-0116, ADR-107).
//

import UIKit

/// Альбомы доступны там же, где покупки: всем участникам обычной группы.
extension ContactChatViewModel {
    /// Обновляется из той же локальной истории, что и чат.
    var albums: GroupAlbums { GroupAlbums.from(albumRows) }

    /// Строки истории этой группы.
    private var albumRows: [ChatMessage] { messages?.store.messages(for: contactID) ?? [] }

    /// Фото чата, которых ещё нет в `album`.
    func photos(for album: Album) -> [AlbumPhoto] { GroupAlbums.candidates(albumRows, for: album) }

    /// Есть участник, который не видит прежние фото.
    var canShareAlbums: Bool { canShop && groupEntry?.missingAlbums(albumRows).isEmpty == false }

    /// Изменения сразу попадают в историю и очередь, даже без сети.
    func changeAlbums(_ changes: [AlbumChange]) async {
        for change in changes {
            guard canShop, let messages else { return }
            await messages.changeAlbum(change, to: contactID)
        }
    }

    /// Повторить альбомы и загрузить их фото для новых участников.
    func shareAlbums() async {
        guard canShop, let messages, let share = groupEntry?.missingAlbums(albumRows) else { return }
        await messages.shareAlbums(share, to: contactID) { canShop }
    }

    /// Ручной повтор при ошибке, не дожидаясь переподключения канала.
    func retryAlbums() async {
        guard let messages else { return }
        for id in albums.failedIDs {
            guard canShop else { break }
            if case .network = await messages.retry(messageID: id, contactID: contactID) { break }
        }
    }

    /// Миниатюра плитки; nil — файла нет или она ещё считается.
    func thumbnail(of photo: AlbumPhoto) -> UIImage? {
        photo.localFile.flatMap { media?.thumbnails.image(for: $0, kind: .image) }
    }

    /// Фото на весь экран; файла ещё нет — скачать, пока он на сервере.
    func openAlbumPhoto(_ photo: AlbumPhoto) async -> AttachmentViewerTarget? {
        if let name = photo.localFile, let url = messages?.store.files?.url(for: name) {
            return AttachmentViewerTarget(id: photo.id, url: url, kind: .image, image: UIImage(contentsOfFile: url.path))
        }
        if photo.canDownload, let source = photo.source {
            await messages?.download(messageID: source.id, contactID: contactID)
        }
        return nil
    }
}
