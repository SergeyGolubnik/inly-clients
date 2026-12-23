//
//  AlbumShare.swift
//  Inly · Сервисы / Альбомы
//
//  Что делает: набор действий и фото для нового участника.
//  Зачем: сервер не отдаёт ему прежние сообщения (ADR-107).
//  Связи: GroupAlbums.missing, MessagesService+Albums.
//

import Foundation

/// Набор для нового участника.
struct AlbumShare: Equatable {
    /// Действия с прежними идентификаторами.
    var changes: [AlbumChange] = []
    /// Фото, которые нужно загрузить заново.
    var copies: [AlbumCopy] = []

    /// Отправлять нечего.
    var isEmpty: Bool { changes.isEmpty && copies.isEmpty }
}
