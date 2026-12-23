//
//  AlbumCopy.swift
//  Inly · Сервисы / Альбомы
//
//  Что делает: одно фото, которое нужно загрузить заново.
//  Зачем: у нового участника нет исходного сообщения с этим фото (ADR-107).
//  Связи: AlbumShare, MessagesService+Albums.
//

import Foundation

/// Копия одного фото.
struct AlbumCopy: Equatable {
    /// Действие `copy`.
    let change: AlbumChange
    /// Фото с файлом на этом устройстве.
    let photo: AlbumPhoto
}
