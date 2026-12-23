//
//  Album.swift
//  Inly · Сервисы / Альбомы
//
//  Что делает: хранит видимое состояние альбома и создаёт следующие действия.
//  Зачем: экран получает готовые фото и не считает версии сам.
//  Связи: GroupAlbums, AlbumChange, ChatAlbumsSheet (C-0116).
//

import Foundation

/// Альбом с максимальной известной версией.
struct Album: Equatable, Identifiable {
    /// Идентификатор альбома.
    let id: String
    /// Название.
    let name: String
    /// Фото, новые первыми.
    let photos: [AlbumPhoto]
    /// Логическая версия.
    let rev: Int

    /// Новое название; nil — менять нечего.
    func rename(_ name: String) -> AlbumChange? {
        let clean = name.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !clean.isEmpty, clean != self.name else { return nil }
        var change = next()
        change.name = clean
        return change
    }

    /// Добавить фото сообщений `ids`, пачками по пределу контракта.
    func add(_ ids: [String]) -> [AlbumChange] { batches(ids) { $0.add = $1 } }

    /// Убрать фото `ids`; сами сообщения остаются в чате.
    func drop(_ ids: [String]) -> [AlbumChange] { batches(ids) { $0.drop = $1 } }

    /// Окончательное удаление альбома.
    func remove() -> AlbumChange {
        var change = next()
        change.removed = true
        return change
    }

    /// Заготовка действия после `step` предыдущих.
    func next(_ step: Int = 0) -> AlbumChange { AlbumChange(id: id, op: AlbumChange.newID(), rev: rev + 1 + step) }

    /// Разные id частями, каждая часть своим действием.
    private func batches(_ ids: [String], _ fill: (inout AlbumChange, [String]) -> Void) -> [AlbumChange] {
        var seen = Set<String>()
        let unique = ids.filter { seen.insert($0).inserted }
        return stride(from: 0, to: unique.count, by: AlbumChange.maxPhotos).enumerated().map { index, start in
            var change = next(index)
            fill(&change, Array(unique[start..<min(start + AlbumChange.maxPhotos, unique.count)]))
            return change
        }
    }
}
