//
//  ChannelService.swift
//  Inly · Каналы
//
//  Что делает: ядро каналов (C-0073, ADR-080, channels.md): лента постов по курсору `seq`, отправка, правка, удаление,
//  реакции, закреп, «прочитано»; пост шифруется один раз ключом эпохи (ChannelCipher). Ключи: подписчик без ключа
//  просит его (`key-requests`); устройство автора при запуске, по кадру/пушу `channel_key_needed` и по `channel_rekey`
//  раздаёт все эпохи (`channel_key`) и при нужде заводит новую эпоху.
//  Зачем: экраны (Ф6) получают готовые расшифрованные посты; раздача ключей не зависит от открытого экрана.
//  Связи: ChannelsBackend, GroupsService, ChannelKeyChannel, ChannelPostStore; как ChannelService.kt на Android.
//

import Foundation
import Observation

/// Каналы устройства.
@MainActor
@Observable
final class ChannelService {
    /// Растёт при любой правке лент и ключей: экраны перечитывают `posts`.
    private(set) var version = 0

    @ObservationIgnored private let backend: ChannelsBackend
    @ObservationIgnored private let groups: GroupsService
    @ObservationIgnored let keys: ChannelKeyChannel
    @ObservationIgnored private let store: ChannelPostStore
    @ObservationIgnored private let secure: SecureStoring?
    @ObservationIgnored private let myName: () -> String?
    @ObservationIgnored private let newID: () -> String
    @ObservationIgnored private var asked: Set<String> = []
    @ObservationIgnored private var registered: Set<String> = []
    @ObservationIgnored private var serving: Set<String> = []
    @ObservationIgnored private var syncing: Set<String> = []
    /// Сервер вложений постов (ChannelMedia.swift); `nil` — фото в постах недоступно.
    @ObservationIgnored var attachments: ChannelAttachmentsBackend?
    /// Папка расшифрованных вложений постов.
    @ObservationIgnored var mediaDirectory: URL?

    /// Постов за запрос ленты (сервер — до 200).
    static let page = 200

    init(backend: ChannelsBackend, groups: GroupsService, keys: ChannelKeyChannel, store: ChannelPostStore,
         secure: SecureStoring?, myName: @escaping () -> String? = { nil },
         newID: @escaping () -> String = { UUID().uuidString.lowercased() }) {
        self.backend = backend
        self.groups = groups
        self.keys = keys
        self.store = store
        self.secure = secure
        self.myName = myName
        self.newID = newID
        store.onChange = { [weak self] in self?.version += 1 }
        keys.store.onChange = { [weak self] in self?.version += 1 }
    }

    // MARK: - Для экранов

    /// Посты канала (без комментариев) по порядку `num`, расшифрованные.
    func posts(_ groupID: String) -> [ChannelPost] { view(groupID).filter { $0.parentID == nil } }

    /// Комментарии к посту по порядку.
    func comments(_ groupID: String, postID: String) -> [ChannelPost] { view(groupID).filter { $0.parentID == postID } }

    /// Нет ключа текущей эпохи: писать нельзя — «Ждём ключ от автора канала».
    func waitingKey(_ groupID: String) -> Bool {
        let ep = groups.find(groupID)?.group.channelEp ?? 0
        return ep >= 1 && !keys.store.has(groupID, ep)
    }

    /// Прочитано до `num`.
    func readUpTo(_ groupID: String) -> Int { store.log(groupID).read }

    /// Время последнего неудалённого поста (без комментариев) — свежесть канала в списке чатов (C-0076); без
    /// расшифровки, по сырым записям ленты.
    func lastPostDate(_ groupID: String) -> Date? {
        _ = version
        let last = store.log(groupID.lowercased()).posts
            .filter { $0.parentID == nil && $0.deletedAt == nil && $0.body != nil }
            .map(\.createdAt).max()
        return last.map { Date(timeIntervalSince1970: TimeInterval($0)) }
    }

    // MARK: - События

    /// Запуск и возврат в приложение: ленты всех каналов и обязанности автора.
    func start() async {
        try? await groups.refresh()
        for entry in groups.groups where entry.group.isChannel {
            await serve(entry.group.id)
            await sync(entry.group.id)
        }
    }

    /// Кадр или пуш `channel_post`: лента канала изменилась.
    func postChanged(_ groupID: String) async { await sync(groupID.lowercased()) }

    /// Кадр или пуш `channel_key_needed`: раздать ключ (если я автор).
    func keyNeeded(_ groupID: String) async { await serve(groupID.lowercased()) }

    /// Канал перечитан (`group_changed`): новая эпоха нужна или ключа нет — раздать или попросить.
    func groupChanged(_ groupID: String) async {
        guard let group = groups.find(groupID)?.group, group.isChannel else { return }
        if group.channelRekey || (group.channelEp >= 1 && !keys.store.has(groupID, group.channelEp)) { await serve(groupID) }
    }

    // MARK: - Действия

    /// Новый канал; контакты — подписчики. Ключ первой эпохи заводит это устройство.
    func createChannel(title: String, contactIDs: [String]) async throws -> String {
        let id = try await groups.createChannel(title: title, contactIDs: contactIDs)
        let ep = max(1, groups.find(id)?.group.channelEp ?? 1)
        keys.store.put(id, [ep: ChannelCipher.newKey()])
        await serve(id)
        return id
    }

    /// Переключатель комментариев (owner/admin).
    func setComments(_ groupID: String, _ on: Bool) async throws { try await groups.setComments(groupID, on) }

    /// Открытие канала: одна страница хвоста `after = seq − page` заново — `read` не двигает `seq`, и свежие `views`
    /// иначе не приходят (channels.md, C-0074); затем обычная `sync`.
    func refresh(_ groupID: String) async {
        let seq = store.log(groupID).seq
        if seq > 0, let (posts, _) = try? await backend.posts(groupID, after: max(0, seq - Self.page), limit: Self.page) {
            store.merge(groupID, posts, seq: seq)
        }
        await sync(groupID)
    }

    /// Лента канала с сервера с моего курсора; ключи недостающих эпох — запросить.
    func sync(_ groupID: String) async {
        guard !syncing.contains(groupID) else { return }
        syncing.insert(groupID)
        defer { syncing.remove(groupID) }
        var after = store.log(groupID).seq
        while true {
            guard let (posts, more) = try? await backend.posts(groupID, after: after, limit: Self.page) else { return }
            let top = posts.map(\.seq).max() ?? after
            store.merge(groupID, posts, seq: top)
            after = top
            if !more || posts.isEmpty { break }
        }
        let missing = Set(store.log(groupID).posts.filter { $0.body != nil && !keys.store.has(groupID, $0.ep) }.map(\.ep))
        for ep in missing.sorted() { await askKey(groupID, ep) }
    }

    /// Пост (или комментарий при `parentID`): текст, вложение `attachmentID` (уже загружено в группу, ключ — в Keychain),
    /// стикер, превью, ответ. Шифр — ключом текущей эпохи; эпоха сменилась — один повтор.
    @discardableResult
    func send(_ groupID: String, text: String?, attachmentID: String? = nil, sticker: ChatSticker? = nil,
              linkPreview: LinkPreview? = nil, replyTo: Int? = nil, parentID: String? = nil) async throws -> ChannelPost {
        var attachment: E2eAttachmentKey?
        if let attachmentID {
            guard let key = attachmentKey(attachmentID) else { throw GroupFailure.other }
            attachment = key
        }
        let body = sticker?.emoji ?? text.flatMap { $0.isEmpty ? nil : $0 }
        var preview = linkPreview.flatMap { $0.fits(text) ? $0 : nil }
        if attachment == nil { preview?.image = false }
        let content = ChannelContent(text: body, attachment: attachment, sticker: sticker, linkPreview: preview,
                                     name: myName().flatMap { $0.isEmpty ? nil : $0 }, replyTo: replyTo)
        let clientID = newID()
        let plain = try JSONEncoder().encode(content)
        return try await withEpoch(groupID) { ep, key in
            guard let sealed = ChannelCipher.seal(key, groupID: groupID, ep: ep, clientID: clientID, plain) else { throw GroupFailure.other }
            return try await self.backend.create(groupID, clientID: clientID, ep: ep, body: sealed, parentID: parentID,
                                                 attachmentIDs: attachmentID.map { [$0] })
        }
    }

    /// Правка своего поста: новый текст, прочее прежнее; шифр — ключом текущей эпохи.
    @discardableResult
    func edit(_ groupID: String, postID: String, text: String) async throws -> ChannelPost {
        guard let old = store.log(groupID).posts.first(where: { $0.id == postID }) else { throw GroupFailure.notFound }
        guard var content = open(groupID, old) else { throw GroupFailure.other }
        content.text = text
        let plain = try JSONEncoder().encode(content)
        return try await withEpoch(groupID) { ep, key in
            guard let sealed = ChannelCipher.seal(key, groupID: groupID, ep: ep, clientID: old.clientID, plain) else { throw GroupFailure.other }
            return try await self.backend.edit(groupID, postID: postID, ep: ep, body: sealed)
        }
    }

    /// Удалить пост или комментарий.
    @discardableResult
    func delete(_ groupID: String, postID: String) async throws -> ChannelPost {
        applied(groupID, try await backend.delete(groupID, postID: postID))
    }

    /// Моя реакция; nil — снять.
    @discardableResult
    func react(_ groupID: String, postID: String, emoji: String?) async throws -> ChannelPost {
        applied(groupID, try await backend.react(groupID, postID: postID, emoji: emoji))
    }

    /// Закрепить/открепить пост (owner/admin).
    @discardableResult
    func pin(_ groupID: String, postID: String, pinned: Bool) async throws -> ChannelPost {
        applied(groupID, try await backend.pin(groupID, postID: postID, pinned: pinned))
    }

    /// Прочитано до `num`: только вверх; сервер считает по нему просмотры.
    func markRead(_ groupID: String, num: Int) async {
        if store.markRead(groupID, num) { try? await backend.read(groupID, num: num) }
    }

    // MARK: - Ключи

    /// Обязанности устройства автора: новая эпоха по `channel_rekey`, затем все ключи тем, кто просил. Подписчику и
    /// автору без ключа текущей эпохи — попросить ключ.
    func serve(_ groupID: String) async {
        guard !serving.contains(groupID) else { return }
        serving.insert(groupID)
        defer { serving.remove(groupID) }
        try? await groups.refresh(groupID)
        guard var entry = groups.find(groupID), entry.group.isChannel else { return }
        guard entry.group.myRole.canManage else {
            if entry.group.channelEp >= 1 { await askKey(groupID, entry.group.channelEp) }
            return
        }
        if entry.group.channelRekey {
            guard let fresh = await rotate(entry) else { return }
            entry = fresh
        }
        let ep = entry.group.channelEp
        let mine = keys.store.keys(groupID)
        if ep >= 1 && mine[ep] == nil {
            await askKey(groupID, ep)
            return
        }
        guard let wanted = try? await backend.keyRequests(groupID), !wanted.isEmpty else { return }
        let active = Set(entry.members.map(\.memberID))
        let targets = wanted.filter { active.contains($0) }
        guard await keys.send(groupID, mine, to: targets) else {
            AppLog.shared.note(.talk, "канал: ключи не ушли (\(targets.count))")
            return
        }
        try? await backend.clearKeyRequests(groupID, wanted)
        AppLog.shared.note(.talk, "канал: ключи разосланы (\(targets.count))")
    }

    /// Новая эпоха: ключ, `POST epoch`, раздача всем; другой автор успел — ждать его ключ.
    private func rotate(_ entry: GroupEntry) async -> GroupEntry? {
        let groupID = entry.group.id
        let key = ChannelCipher.newKey()
        do {
            let ep = try await backend.epoch(groupID, ep: entry.group.channelEp + 1)
            keys.store.put(groupID, [ep: key])
        } catch {
            AppLog.shared.note(.talk, "канал: новая эпоха не заведена (\(error))")
            try? await groups.refresh(groupID)
            return nil
        }
        try? await groups.refresh(groupID)
        guard let fresh = groups.find(groupID) else { return nil }
        _ = await keys.send(groupID, keys.store.keys(groupID), to: fresh.members.map(\.memberID))
        return fresh
    }

    /// Попросить ключ эпохи у авторов — один раз за запуск.
    private func askKey(_ groupID: String, _ ep: Int) async {
        let mark = "\(groupID):\(ep)"
        guard !keys.store.has(groupID, ep), !asked.contains(mark) else { return }
        asked.insert(mark)
        do { try await backend.requestKey(groupID) } catch { asked.remove(mark) }
    }

    // MARK: - Внутреннее

    /// Отправка с ключом текущей эпохи; эпоха сменилась под отправкой (`noKey` от сервера) — канал заново и один повтор.
    private func withEpoch(_ groupID: String, _ send: (Int, Data) async throws -> ChannelPostDTO) async throws -> ChannelPost {
        for attempt in 0..<2 {
            guard let ep = groups.find(groupID)?.group.channelEp else { throw GroupFailure.notFound }
            guard let key = keys.store.key(groupID, ep) else {
                await askKey(groupID, ep)
                throw GroupFailure.noKey
            }
            do {
                return applied(groupID, try await send(ep, key))
            } catch GroupFailure.noKey where attempt == 0 {
                try? await groups.refresh(groupID)
            }
        }
        throw GroupFailure.noKey
    }

    private func applied(_ groupID: String, _ dto: ChannelPostDTO) -> ChannelPost {
        store.merge(groupID, [dto], seq: 0)
        return model(groupID, dto, me: groups.find(groupID)?.group.myMemberID)
    }

    private func view(_ groupID: String) -> [ChannelPost] {
        _ = version
        let me = groups.find(groupID)?.group.myMemberID
        return store.log(groupID).posts.map { model(groupID, $0, me: me) }
    }

    private func model(_ groupID: String, _ dto: ChannelPostDTO, me: String?) -> ChannelPost {
        let deleted = dto.deletedAt != nil || dto.body == nil
        let content = deleted ? nil : open(groupID, dto)
        let key = content?.attachment.flatMap { dto.attachmentIDs.contains($0.id.lowercased()) ? $0 : nil }
        if let key, !registered.contains(key.id) {
            registered.insert(key.id)
            storeAttachmentKey(key)
        }
        let sticker = content?.sticker
        return ChannelPost(
            id: dto.id, num: dto.num, seq: dto.seq, authorMemberID: dto.authorMemberID, parentID: dto.parentID, ep: dto.ep,
            createdAt: Date(timeIntervalSince1970: TimeInterval(dto.createdAt)),
            editedAt: dto.editedAt.map { Date(timeIntervalSince1970: TimeInterval($0)) },
            deleted: deleted, pinned: dto.pinned, commentCount: dto.commentCount, views: dto.views, reactions: dto.reactions,
            myReaction: dto.myReaction, text: content?.text,
            attachment: key.map { ChannelAttachment(id: $0.id, mime: $0.mime, name: $0.name, size: $0.size) },
            sticker: sticker,
            linkPreview: sticker == nil ? content?.linkPreview?.received(text: content?.text, hasAttachment: key != nil) : nil,
            authorName: content?.name, replyTo: content?.replyTo, locked: !deleted && content == nil,
            mine: me.map { $0 == dto.authorMemberID.lowercased() } ?? false)
    }

    private func open(_ groupID: String, _ dto: ChannelPostDTO) -> ChannelContent? {
        guard let body = dto.body, let key = keys.store.key(groupID, dto.ep),
              let plain = ChannelCipher.open(key, groupID: groupID, ep: dto.ep, clientID: dto.clientID, body) else { return nil }
        return try? JSONDecoder().decode(ChannelContent.self, from: plain)
    }

    /// Ключ вложения есть на устройстве (пришёл с постом или своё).
    func hasAttachmentKey(_ id: String) -> Bool { attachmentKey(id) != nil }

    /// Ключ своего вложения из Keychain (`e2e.att.<id>`, как SealedMessagesBackend).
    private func attachmentKey(_ id: String) -> E2eAttachmentKey? {
        secure?.string(for: "e2e.att.\(id)").flatMap { try? JSONDecoder().decode(E2eAttachmentKey.self, from: Data($0.utf8)) }
    }

    /// Ключ вложения поста — в Keychain: скачивание расшифрует его, как у группы.
    private func storeAttachmentKey(_ key: E2eAttachmentKey) {
        if let data = try? JSONEncoder().encode(key), let text = String(data: data, encoding: .utf8) {
            secure?.set(text, for: "e2e.att.\(key.id)")
        }
    }
}
