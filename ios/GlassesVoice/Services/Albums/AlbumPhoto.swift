//
//  AlbumPhoto.swift
//  Inly · Сервисы / Альбомы
//
//  Что делает: фото альбома и строка истории, где лежит его файл.
//  Зачем: исходное сообщение и копия для новичка показываются одинаково.
//  Связи: GroupAlbums, ChatAlbumPage (C-0116).
//

import Foundation

/// Фото альбома.
struct AlbumPhoto: Equatable, Identifiable {
    /// Id исходного сообщения.
    let id: String
    /// Когда фото отправили в чат, секунды Unix; 0 — неизвестно.
    let at: Int
    /// Строка истории с файлом: исходное сообщение или копия; nil — фото здесь недоступно.
    let source: ChatMessage?

    /// Файл в папке вложений.
    var localFile: String? { source?.attachment?.localFile }

    /// Файла здесь нет, но сервер его ещё хранит.
    var canDownload: Bool { localFile == nil && source?.attachment?.available == true }
}
