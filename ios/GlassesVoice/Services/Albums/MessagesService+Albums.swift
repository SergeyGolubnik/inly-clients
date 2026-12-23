//
//  MessagesService+Albums.swift
//  Inly · Сервисы / Альбомы
//
//  Что делает: отправляет изменения альбомов и открывает прежние фото новому участнику.
//  Зачем: сервер не отдаёт новичку прежние сообщения, поэтому фото ему открывает любой участник (ADR-107).
//  Связи: MessagesService+Actions (`sendGroupData`), GroupAlbums.missing, GroupMember.joinedAt, ContactChatViewModel+Albums.
//

import Foundation

/// Альбомы группы.
extension MessagesService {
    /// Изменение альбома; копия фото (`photo`) сначала загружает файл той же очередью, что и обычное вложение.
    @discardableResult
    func changeAlbum(_ change: AlbumChange, to contactID: String, photo: ChatAttachment? = nil) async -> MessageFailure? {
        guard let alb = change.complete(hasFile: photo != nil) else { return .rejected }
        return await sendGroupData(to: contactID) {
            $0.alb = alb
            $0.attachment = photo
        }
    }

    /// Отправляет `share`: сначала действия, затем фото по одному. `allowed` проверяется перед каждой отправкой: из
    /// группы могли удалить. Файл копируется, чтобы очередь пережила удаление исходного сообщения.
    func shareAlbums(_ share: AlbumShare, to contactID: String, allowed: () -> Bool) async {
        for change in share.changes where allowed() { await changeAlbum(change, to: contactID) }
        for copy in share.copies where allowed() {
            guard let files = store.files, var photo = copy.photo.source?.attachment, let name = photo.localFile,
                  let file = try? files.copy(from: files.url(for: name)) else { continue }
            photo.localFile = file
            photo.serverID = nil
            photo.available = false
            photo.transfer = .idle
            photo.progress = 0
            await changeAlbum(copy.change, to: contactID, photo: photo)
        }
    }

    /// Копия не нужна тому, у кого есть само сообщение с фото.
    func isSpareCopy(_ message: ChatMessage) -> Bool {
        guard let id = message.alb?.copy,
              let original = store.message(id: id, contactID: message.contactID)?.attachment else { return false }
        return original.isLocal || original.available
    }
}

/// Кому открыть альбомы.
extension GroupEntry {
    /// Чего не видел последний вступивший участник. Себя не считаем: свои альбомы я вижу.
    func missingAlbums(_ messages: [ChatMessage]) -> AlbumShare {
        guard let joined = members.filter({ !$0.me }).compactMap(\.joinedAt).max() else { return AlbumShare() }
        return GroupAlbums.missing(messages, joinedAt: joined)
    }
}
