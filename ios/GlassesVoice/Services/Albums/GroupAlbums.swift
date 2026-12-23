//
//  GroupAlbums.swift
//  Inly · Сервисы / Альбомы
//
//  Что делает: сводит изменения альбомов одной группы независимо от порядка их доставки.
//  Зачем: одновременные добавления, удаления и новое название не должны затирать друг друга (ADR-107).
//  Связи: ChatMessage.alb, AlbumChange, Album; MessagesStore по этому же своду бережёт файлы. Образец — GroupAlbums.kt.
//

import Foundation

/// Альбомы группы с состоянием очереди.
struct GroupAlbums: Equatable {
    /// Альбомы по названию.
    let albums: [Album]
    /// Есть изменения без подтверждения.
    let pending: Bool
    /// Строки для повтора отправки.
    let failedIDs: [String]

    /// Сборка из локальной истории одной группы: порядок прихода и повторы на итог не влияют.
    static func from(_ messages: [ChatMessage]) -> GroupAlbums {
        let rows = rows(messages)
        guard !rows.isEmpty else { return GroupAlbums(albums: [], pending: false, failedIDs: []) }
        let sources = Sources(messages)
        let albums = groups(rows).compactMap { id, changes -> Album? in
            // Альбом виден, только когда известно название.
            guard let name = changes.filter({ $0.name != nil }).max(by: earlier)?.name else { return nil }
            let photos = present(changes).compactMap(sources.photo).sorted { ($1.at, $0.id) < ($0.at, $1.id) }
            return Album(id: id, name: name, photos: photos, rev: changes.map(\.rev).max() ?? 1)
        }
        // Удалённый альбом уже скрыт, но его удаление тоже может ждать отправки.
        let pending = rows.filter { $0.outgoing && $0.delivery != .sent }
        return GroupAlbums(albums: albums.sorted { ($0.name.lowercased(), $0.id) < ($1.name.lowercased(), $1.id) },
                           pending: !pending.isEmpty, failedIDs: pending.filter { $0.delivery == .failed }.map(\.id))
    }

    /// Id сообщений, чьи фото лежат хотя бы в одном альбоме: их файлы предел истории не вытесняет.
    static func photoIDs(_ messages: [ChatMessage]) -> Set<String> {
        groups(rows(messages)).values.reduce(into: []) { $0.formUnion(present($1)) }
    }

    /// Id строк с копиями, которые больше не нужны: фото точно изъято из всех альбомов или исходное сообщение удалено.
    /// Копию, чьё добавление ещё не пришло, не трогаем.
    static func staleCopies(_ messages: [ChatMessage]) -> Set<String> {
        let copies = messages.filter { $0.alb?.copy != nil && $0.delivery == .sent }
        guard !copies.isEmpty else { return [] }
        let kept = photoIDs(messages)
        // Изъятие известно, если по фото есть хоть одно действие, но ни в одном альбоме оно не выиграло.
        let touched = Set(messages.flatMap { ($0.alb?.add ?? []) + ($0.alb?.drop ?? []) })
        // Действия удалённого альбома хранилище уже стёрло, осталась только метка.
        let removed = Set(messages.compactMap { $0.alb?.removed == true ? $0.alb?.id : nil })
        let deleted = Set(messages.filter(\.deleted).map(\.id))
        return Set(copies.filter { row in
            guard let change = row.alb, let id = change.copy else { return false }
            return deleted.contains(id) || (!kept.contains(id) && (touched.contains(id) || removed.contains(change.id)))
        }.map(\.id))
    }

    /// Фото чата, которые можно добавить в `album`, новые первыми. Исчезающие альбом не продлевает.
    static func candidates(_ messages: [ChatMessage], for album: Album) -> [AlbumPhoto] {
        let present = Set(album.photos.map(\.id))
        return messages.filter { $0.canJoinAlbum && !present.contains($0.id) }
            .sorted { $0.createdAt > $1.createdAt }
            .map { AlbumPhoto(id: $0.id, at: $0.seconds, source: $0) }
    }

    /// Изъятия фото `messageID` из всех альбомов, где оно есть: сообщение удалили у всех.
    static func dropEverywhere(_ messages: [ChatMessage], _ messageID: String) -> [AlbumChange] {
        groups(rows(messages)).filter { present($0.value).contains(messageID) }.map { id, changes in
            AlbumChange(id: id, op: AlbumChange.newID(), rev: (changes.map(\.rev).max() ?? 1) + 1, drop: [messageID])
        }
    }

    /// Что отправить вступившему в `joinedAt`: выигравшие действия дословно и копии видимых фото, отправленных до него.
    /// Уже повторённое, в том числе из очереди, не повторяем.
    static func missing(_ messages: [ChatMessage], joinedAt: Int) -> AlbumShare {
        let rows = rows(messages)
        let fresh = rows.filter { $0.seconds > joinedAt }.compactMap(\.alb)
        let known = Set(fresh.map(\.op))
        // Одно фото бывает в нескольких альбомах, копия нужна одна.
        var copied = Set(fresh.compactMap(\.copy))
        let byID = groups(rows)
        let albums = from(messages).albums
        var share = AlbumShare(changes: albums.flatMap { winners(byID[$0.id] ?? []) }.filter { !known.contains($0.op) })
        for album in albums {
            for photo in album.photos where (1...max(1, joinedAt)).contains(photo.at) && photo.localFile != nil {
                guard copied.insert(photo.id).inserted else { continue }
                var change = album.next()
                change.copy = photo.id
                change.at = photo.at
                share.copies.append(AlbumCopy(change: change, photo: photo))
            }
        }
        return share
    }

    /// Строки альбомов в истории.
    private static func rows(_ messages: [ChatMessage]) -> [ChatMessage] { messages.filter { !$0.deleted && $0.alb != nil } }

    /// Действия живых альбомов по id: удаление имеет приоритет даже перед запоздалой правкой.
    private static func groups(_ rows: [ChatMessage]) -> [String: [AlbumChange]] {
        Dictionary(grouping: rows.compactMap(\.alb), by: \.id).filter { !$0.value.contains { $0.removed == true } }
    }

    /// Равные версии различаем по идентификатору действия, без часов устройства.
    private static func earlier(_ lhs: AlbumChange, _ rhs: AlbumChange) -> Bool { (lhs.rev, lhs.op) < (rhs.rev, rhs.op) }

    /// Последнее действие по каждому фото.
    private static func states(_ changes: [AlbumChange]) -> [String: AlbumChange] {
        changes.sorted(by: earlier).reduce(into: [:]) { result, change in
            for id in (change.add ?? []) + (change.drop ?? []) { result[id] = change }
        }
    }

    /// Фото, по которым выиграло добавление.
    private static func present(_ changes: [AlbumChange]) -> Set<String> {
        Set(states(changes).filter { $0.value.add != nil }.keys)
    }

    /// Действия, определяющие альбом: название, изъятия, добавления.
    private static func winners(_ changes: [AlbumChange]) -> [AlbumChange] {
        let name = changes.filter { $0.name != nil }.max(by: earlier)
        var seen = Set<String>()
        let states = states(changes).values.filter { seen.insert($0.op).inserted }.sorted(by: earlier)
        return [name].compactMap { $0 } + states.filter { $0.drop != nil } + states.filter { $0.add != nil }
    }
}

/// Поиск файла фото: своё сообщение важнее копии, файл на устройстве важнее файла на сервере.
private struct Sources {
    /// Обычные сообщения по id.
    private let originals: [String: ChatMessage]
    /// Копии по id исходного сообщения.
    private let copies: [String: [ChatMessage]]

    /// Раскладывает историю группы.
    init(_ messages: [ChatMessage]) {
        originals = Dictionary(messages.filter { $0.alb == nil }.map { ($0.id, $0) }, uniquingKeysWith: { $1 })
        copies = Dictionary(grouping: messages.filter { $0.alb?.copy != nil && !$0.deleted }) { $0.alb?.copy ?? "" }
    }

    /// Фото альбома; nil — исходное сообщение удалено у всех или это не фото.
    func photo(_ id: String) -> AlbumPhoto? {
        let original = originals[id]
        if original?.deleted == true { return nil }
        if let kind = original?.attachment?.kind, kind != .image { return nil }
        let copied = copies[id] ?? []
        let rows = [original].compactMap { $0 } + copied
        let source = rows.first { $0.attachment?.localFile != nil } ?? rows.first { $0.attachment?.available == true }
        return AlbumPhoto(id: id, at: original?.seconds ?? copied.lazy.compactMap { $0.alb?.at }.first ?? 0, source: source)
    }
}

/// Что нужно альбомам от сообщения.
extension ChatMessage {
    /// Время создания, секунды Unix.
    fileprivate var seconds: Int { Int(createdAt.timeIntervalSince1970) }

    /// Обычное отправленное фото, которое переживёт таймер чата.
    var canJoinAlbum: Bool {
        attachment?.kind == .image && !attachmentIsLinkImage && !deleted && !isUnsent && delivery == .sent
            && expiresAt == nil && (disappearS ?? 0) == 0
    }
}
