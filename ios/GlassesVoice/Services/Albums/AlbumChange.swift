//
//  AlbumChange.swift
//  Inly · Сервисы / Альбомы
//
//  Что делает: описывает и проверяет изменение общего альбома группы.
//  Зачем: пустые названия, чужие ссылки и смешанные действия нельзя включать в альбом (ADR-107).
//  Связи: GroupAlbums, Album, ChatMessage.alb, E2eContent, history-package.md; тот же формат в AlbumChange.kt.
//

import Foundation

/// Ровно одно действие с альбомом. Повторно отправляется с тем же `op`.
struct AlbumChange: Codable, Equatable {
    /// Размер названия в единицах UTF-16.
    static let maxName = 120
    /// Сколько фото меняет одно действие.
    static let maxPhotos = 50
    /// Время до 2100 года, секунды Unix.
    private static let times = 1...4_102_444_799

    /// Идентификатор альбома.
    let id: String
    /// Идентификатор действия.
    let op: String
    /// Логическая версия альбома без привязки к часам устройства.
    let rev: Int
    /// Новое название; при первой версии создаёт альбом.
    var name: String?
    /// Id сообщений с фото, добавленных в альбом.
    var add: [String]?
    /// Id сообщений с фото, убранных из альбома.
    var drop: [String]?
    /// Id сообщения, чьё фото приложено для тех, у кого этого сообщения нет.
    var copy: String?
    /// Время исходного сообщения копии, секунды Unix.
    var at: Int?
    /// Удаление альбома окончательно.
    var removed: Bool?

    /// Только верная операция попадает в историю; название обрезано.
    var normalized: AlbumChange? {
        var result = self
        result.name = name?.trimmingCharacters(in: .whitespacesAndNewlines)
        let actions = [name != nil, add != nil, drop != nil, copy != nil, removed != nil]
        guard Self.isID(id), Self.isID(op), (1...1_000_000_000).contains(rev),
              actions.filter({ $0 }).count == 1, rev > 1 || name != nil, result.hasValidFields else { return nil }
        return result
    }

    /// Каждое указанное поле само по себе верно.
    private var hasValidFields: Bool {
        if let name, name.isEmpty || name.utf16.count > Self.maxName { return false }
        for ids in [add, drop].compactMap({ $0 }) {
            guard (1...Self.maxPhotos).contains(ids.count), Set(ids).count == ids.count, ids.allSatisfy(Self.isID) else { return false }
        }
        if let copy, !Self.isID(copy) { return false }
        if let at, !Self.times.contains(at) { return false }
        return (copy != nil) == (at != nil) && removed != false
    }

    /// Операция верна, а файл приложен ровно тогда, когда это копия.
    func complete(hasFile: Bool) -> AlbumChange? { (copy != nil) == hasFile ? normalized : nil }

    /// Новый альбом.
    static func create(_ name: String) -> AlbumChange {
        AlbumChange(id: newID(), op: newID(), rev: 1, name: name.trimmingCharacters(in: .whitespacesAndNewlines))
    }

    /// Случайный идентификатор в нижнем регистре.
    static func newID() -> String { UUID().uuidString.lowercased() }

    /// Каноническая запись UUID.
    private static func isID(_ text: String) -> Bool { UUID(uuidString: text)?.uuidString.lowercased() == text }
}
