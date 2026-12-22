//
//  ChannelViewModel.swift
//  Inly · Каналы (C-0073)
//
//  Что делает: связывает ленту, права и действия с экраном канала и веткой комментариев.
//  Зачем: права, подготовка текста и обработка ошибок не зависят от SwiftUI.
//  Связи: ChannelService, GroupsService, ChannelScreen, ChannelComments.
//

import Foundation
import Observation
import UIKit

/// Состояние одного открытого канала.
@MainActor
@Observable
final class ChannelViewModel {
    /// Идентификатор группы канала.
    let groupID: String
    /// Лента, ключи эпох и действия над постами.
    private let channels: ChannelService
    /// Метаданные канала и роль участника.
    private let groups: GroupsService
    /// Папка файлов вложений; nil — фото в постах недоступно (превью, тесты без папки).
    @ObservationIgnored private let files: AttachmentFiles?
    /// Метка моего контакта по его id: имя комментатора без `n` (C-0074).
    @ObservationIgnored private let contactLabel: (String) -> String?

    /// Ошибка действия на экране ленты.
    private(set) var errorText: String?
    /// Ошибка отправки внутри листа комментариев.
    private(set) var commentError: String?
    /// Не отправляем два изменения одновременно.
    private(set) var isActing = false
    /// Идентификатор редактируемого поста, если открыт редактор.
    private(set) var editingID: String?
    /// Ветка, открытая поверх ленты.
    private(set) var openThread: Thread?
    /// Подготовленное фото нового поста (файл в папке вложений).
    @ObservationIgnored private var pendingPhoto: ChatAttachment?
    /// Миниатюра выбранного фото в композере.
    private(set) var photoPreview: UIImage?
    /// Идёт загрузка фото поста на сервер.
    private(set) var isUploadingPhoto = false
    /// Фото поста, открытое на весь экран.
    var viewer: AttachmentViewerTarget?
    /// Скачанные фото ленты по id вложения.
    private(set) var mediaImages: [String: UIImage] = [:]
    /// Файлы скачанных фото ленты по id вложения.
    @ObservationIgnored private var mediaURLs: [String: URL] = [:]
    /// Id вложений, которые уже качаются: без повторных запросов.
    @ObservationIgnored private var mediaLoading: Set<String> = []
    /// Незавершённые скачивания фото ленты: не отменяются вместе со строкой списка.
    @ObservationIgnored private var mediaTasks: [String: Task<Void, Never>] = [:]
    /// Id вложений, которые не удалось скачать или показать.
    private(set) var failedMedia: Set<String> = []

    /// Элемент для показа листа комментариев.
    struct Thread: Identifiable {
        /// Идентификатор родительского поста.
        let id: String
    }

    /// Реакции из контекстного меню.
    static let emojis = ["👍", "❤️", "😂", "😮", "😢", "🔥"]

    /// Модель над существующими сервисами, без запроса до открытия ленты.
    init(groupID: String, channels: ChannelService, groups: GroupsService, files: AttachmentFiles? = nil,
         contactLabel: @escaping (String) -> String? = { _ in nil }) {
        self.groupID = groupID
        self.channels = channels
        self.groups = groups
        self.files = files
        self.contactLabel = contactLabel
    }

    /// Метаданные из наблюдаемого кэша групп.
    private var group: ChatGroup? { groups.find(groupID)?.group }
    /// Название для шапки.
    var title: String { group?.title ?? L10n.Channels.kind }
    /// Локализованное число подписчиков для шапки.
    var subscriberText: String { Self.formatSubscribers(group?.subscriberCount ?? 0) }
    /// Только авторы канала публикуют посты верхнего уровня.
    var canPost: Bool { group?.myRole.canManage == true }
    /// Состояние переключателя канала.
    var comments: Bool { group?.comments == true }
    /// Пока нет ключа эпохи, нельзя отправить пост или комментарий.
    var waitingKey: Bool { channels.waitingKey(groupID) }
    /// Фото можно приложить: есть папка вложений.
    var canAttachPhoto: Bool { files != nil }
    /// Сервис читает version: Observation обновляет экран при изменении постов или ключей.
    var posts: [ChannelPost] { channels.posts(groupID) }

    // MARK: - Фото поста

    /// Выбранное в галерее фото: сжать в JPEG в папке вложений и показать миниатюру.
    func setPhoto(data: Data?) {
        guard !isActing else { return }
        guard let data, let files else {
            errorText = L10n.Channels.photoError
            return
        }
        let preparer = AttachmentPreparer(files: files, maxBytes: BackendFeatures.fallbackAttachmentMaxBytes)
        do {
            let photo = try preparer.photo(data: data, hd: false)
            guard let name = photo.localFile, let preview = UIImage(contentsOfFile: files.url(for: name).path) else {
                if let name = photo.localFile { files.remove(name) }
                errorText = L10n.Channels.photoError
                return
            }
            discardPendingPhoto()
            pendingPhoto = photo
            photoPreview = preview
            if errorText == L10n.Channels.photoError { errorText = nil }
        } catch {
            errorText = L10n.Channels.photoError
        }
    }

    /// Убрать выбранное фото из композера (крестик).
    func removePhoto() {
        guard !isActing else { return }
        discardPendingPhoto()
        if errorText == L10n.Channels.photoError { errorText = nil }
    }

    /// Удалить временный файл подготовленного фото.
    private func discardPendingPhoto() {
        if let name = pendingPhoto?.localFile { files?.remove(name) }
        pendingPhoto = nil
        photoPreview = nil
    }

    /// Скачать фото поста один раз (кэш в памяти и на диске); параллельные вызовы не дублируются.
    /// Скачивание идёт отдельной задачей: отмена строки ленты при скролле его не прерывает.
    func loadMedia(_ attachment: ChannelAttachment) async {
        let id = attachment.id.lowercased()
        guard attachment.mime.hasPrefix("image/"), mediaImages[id] == nil,
              !mediaLoading.contains(id), !failedMedia.contains(id) else { return }
        if let running = mediaTasks[id] {
            await running.value
            return
        }
        mediaLoading.insert(id)
        let task = Task { [weak self] in
            guard let self else { return }
            let url = await self.channels.media(id)
            if let url, let image = UIImage(contentsOfFile: url.path) {
                self.mediaURLs[id] = url
                self.mediaImages[id] = image
            } else {
                self.failedMedia.insert(id)
            }
            self.mediaLoading.remove(id)
            self.mediaTasks[id] = nil
        }
        mediaTasks[id] = task
        await task.value
    }

    /// Кэшированное фото ленты по вложению.
    func mediaImage(for attachment: ChannelAttachment) -> UIImage? {
        mediaImages[attachment.id.lowercased()]
    }

    /// Фото не скачалось или не открылось.
    func mediaFailed(for attachment: ChannelAttachment) -> Bool {
        failedMedia.contains(attachment.id.lowercased())
    }

    /// Открыть фото поста на весь экран.
    func openPhoto(_ attachment: ChannelAttachment) {
        let id = attachment.id.lowercased()
        guard attachment.mime.hasPrefix("image/"), let image = mediaImages[id], let url = mediaURLs[id] else { return }
        viewer = AttachmentViewerTarget(id: id, url: url, kind: .image, image: image)
    }

    /// Комментарии только выбранного поста, по порядку публикации.
    func replies(to parentID: String) -> [ChannelPost] {
        channels.comments(groupID, postID: parentID)
    }

    /// Подпись автора поста: имя из содержимого, иначе название канала.
    func authorName(for post: ChannelPost) -> String {
        post.authorName ?? title
    }

    /// Подпись комментария: свой — «Вы» (C-0076), иначе метка моего контакта по участнику, имя из содержимого (`n`),
    /// иначе «Автор» или «Подписчик» по роли (C-0074; как имя отправителя в группе).
    func commentAuthor(for post: ChannelPost) -> String {
        if post.mine { return L10n.Groups.memberMe }
        let member = groups.find(groupID)?.members.first { $0.memberID.lowercased() == post.authorMemberID.lowercased() }
        if let contactID = member?.contactID, let label = contactLabel(contactID), !label.isEmpty { return label }
        if let written = post.authorName?.trimmingCharacters(in: .whitespacesAndNewlines), !written.isEmpty { return written }
        if let member, !member.role.canManage { return L10n.Channels.roleSubscriber }
        return L10n.Channels.postAuthor
    }

    /// Запросить хвост ленты заново (свежие `views`) и последние изменения, затем отметить ленту прочитанной.
    func load() async {
        await channels.refresh(groupID)
        await markLatestRead()
    }

    /// Сдвинуть курсор до последнего поста, не включая ветки комментариев.
    func markLatestRead() async {
        if let latest = posts.last { await channels.markRead(groupID, num: latest.num) }
    }

    /// Редактируется только свой доступный пост; фото нового черновика остаётся, во время действия правка недоступна.
    func beginEdit(_ post: ChannelPost) {
        guard !isActing, canPost, post.mine, !post.locked, !post.deleted else { return }
        editingID = post.id
    }

    /// Выйти из редактора без сохранения.
    func cancelEdit() { editingID = nil }

    /// Отправить пост или сохранить правку; false оставляет текст в поле ввода.
    func send(_ draft: String) async -> Bool {
        let text = draft.trimmingCharacters(in: .whitespacesAndNewlines)
        let editID = editingID
        if let editID {
            guard canPost, !text.isEmpty else { return false }
            let success = await perform { try await channels.edit(groupID, postID: editID, text: text) }
            if success, editingID == editID { cancelEdit() }
            return success
        }
        let photo = pendingPhoto
        guard canPost, !text.isEmpty || photo != nil else { return false }
        if photo != nil { isUploadingPhoto = true }
        let success = await perform {
            if let photo {
                guard let files, let name = photo.localFile else { throw ChannelPhotoUploadError() }
                let attachmentID: String
                do {
                    attachmentID = try await channels.uploadAttachment(groupID, file: files.url(for: name), mime: photo.mime,
                                                                        name: photo.name, width: photo.width, height: photo.height)
                } catch {
                    throw ChannelPhotoUploadError()
                }
                try await channels.send(groupID, text: text.isEmpty ? nil : text, attachmentID: attachmentID)
            } else {
                try await channels.send(groupID, text: text)
            }
        }
        if photo != nil { isUploadingPhoto = false }
        if success, photo != nil {
            discardPendingPhoto()
            if errorText == L10n.Channels.photoError { errorText = nil }
        }
        return success
    }

    /// Удалить пост; при успехе закрыть его редактор.
    func delete(_ post: ChannelPost) async {
        guard canPost, !post.deleted else { return }
        if await perform({ try await channels.delete(groupID, postID: post.id) }), editingID == post.id { cancelEdit() }
    }

    /// Переключить закреп у поста.
    func pin(_ post: ChannelPost) async {
        guard canPost, !post.deleted else { return }
        _ = await perform { try await channels.pin(groupID, postID: post.id, pinned: !post.pinned) }
    }

    /// Второй выбор той же реакции снимает её; читаем актуальную строку ленты.
    func react(_ post: ChannelPost, emoji: String) async {
        guard let current = posts.first(where: { $0.id == post.id }), !current.deleted else { return }
        let selection = current.myReaction == emoji ? nil : emoji
        _ = await perform { try await channels.react(groupID, postID: post.id, emoji: selection) }
    }

    /// Ветка доступна, пока комментарии разрешены; под удалённым постом — только если остались ответы (ERR-0363).
    func canOpenComments(_ post: ChannelPost) -> Bool {
        comments && (!post.deleted || post.commentCount > 0)
    }

    /// Пост ветки удалён: ответы можно читать, написать новый нельзя (ERR-0363).
    func isReadOnlyThread(_ parentID: String) -> Bool {
        posts.contains { $0.id == parentID && $0.deleted }
    }

    /// Показать доступную ветку.
    func openComments(_ post: ChannelPost) {
        guard canOpenComments(post) else { return }
        commentError = nil
        openThread = Thread(id: post.id)
    }

    /// Закрыть ветку и сбросить её ошибку.
    func closeComments() {
        openThread = nil
        commentError = nil
    }

    /// Отправить комментарий от любого участника по идентификатору поста.
    func sendComment(_ draft: String, parentID: String) async -> Bool {
        let text = draft.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !text.isEmpty, !isReadOnlyThread(parentID) else { return false }
        guard comments else {
            commentError = L10n.Channels.errorCommentsOff
            return false
        }
        return await perform(inThread: true) { try await channels.send(groupID, text: text, parentID: parentID) }
    }

    /// Автор включает и выключает комментарии сразу для канала.
    func toggleComments() async {
        guard canPost else { return }
        let enable = !comments
        _ = await perform { try await channels.setComments(groupID, enable) }
    }

    /// Выполнить изменение и показать ошибку в том же окне, где запущено действие.
    private func perform(inThread: Bool = false, _ action: () async throws -> Void) async -> Bool {
        guard !isActing else { return false }
        isActing = true
        if inThread { commentError = nil } else { errorText = nil }
        defer { isActing = false }
        do {
            try await action()
            return true
        } catch {
            if inThread { commentError = Self.message(for: error) } else { errorText = Self.message(for: error) }
            return false
        }
    }

    /// Тексты ошибок канала; общие отказы совпадают с группами.
    static func message(for error: Error) -> String {
        if error is ChannelPhotoUploadError { return L10n.Channels.photoError }
        switch error as? GroupFailure {
        case .commentsOff?: return L10n.Channels.errorCommentsOff
        case .noKey?: return L10n.Channels.waitingKey
        case .needsUpdate?: return L10n.Channels.errorNeedsUpdate
        case .forbidden?: return L10n.Channels.errorForbidden
        default: return GroupFailure.text(error)
        }
    }

    /// Число подписчиков для заголовка и списка чатов; формы хранятся в таблицах строк.
    nonisolated static func formatSubscribers(_ count: Int) -> String {
        if Localizer.languageCode == "ru" {
            if (11...14).contains(count % 100) { return L10n.Channels.subscriberMany(count) }
            switch count % 10 {
            case 1: return L10n.Channels.subscriberOne(count)
            case 2...4: return L10n.Channels.subscriberFew(count)
            default: return L10n.Channels.subscriberMany(count)
            }
        }
        return count == 1 ? L10n.Channels.subscriberOne(count) : L10n.Channels.subscriberMany(count)
    }
}

/// Ошибка загрузки фото поста: показываем «Не удалось загрузить фото».
private struct ChannelPhotoUploadError: Error {}

#if DEBUG
/// Данные канала для превью, без сети и записи на диск.
extension ChannelViewModel {
    /// Модель с примером поста и комментария.
    static func preview() -> ChannelViewModel {
        let groupID = "preview-channel"
        let keys = ChannelKeyStore(secure: InMemorySecureStore())
        let key = ChannelCipher.newKey()
        keys.put(groupID, [1: key])
        let store = ChannelPostStore(directory: nil)
        let texts = ["See you in the courtyard on Saturday.", "Thanks for the update!"]
        let previewPosts = texts.enumerated().map { index, text in
            let id = index == 0 ? "preview-post" : "preview-comment"
            let parent = index == 0 ? nil : "preview-post"
            let content = ChannelContent(text: text, name: index == 0 ? "Anna" : "Max")
            let body = (try? JSONEncoder().encode(content)).flatMap {
                ChannelCipher.seal(key, groupID: groupID, ep: 1, clientID: id, $0)
            }
            return ChannelPostDTO(id: id, clientID: id, num: index + 1, seq: index + 1, authorMemberID: "me",
                                  parentID: parent, ep: 1, body: body, createdAt: Int(Date().timeIntervalSince1970))
        }
        store.merge(groupID, previewPosts, seq: previewPosts.count)
        let groups = GroupsService(backend: PreviewGroups(), engine: nil, fileURL: nil)
        let service = ChannelService(backend: HTTPChannelsBackend { nil }, groups: groups,
                                     keys: ChannelKeyChannel(store: keys), store: store, secure: nil)
        Task { try? await groups.refresh(groupID) }
        return ChannelViewModel(groupID: groupID, channels: service, groups: groups)
    }

    /// Источник метаданных примерного канала для превью.
    private final class PreviewGroups: GroupsBackend {
        /// Название, роль автора и включённые комментарии.
        func get(_ id: String) async throws -> GroupEntry {
            let group = ChatGroup(id: id, title: "Courtyard news", photoVersion: nil, myRole: .owner, myMemberID: "me",
                                  joinApproval: false, muted: false, memberCount: 7, createdAt: Date(), kind: .channel,
                                  comments: true, subscriberCount: 6, channelEp: 1)
            return GroupEntry(group: group, members: [])
        }

        /// Один демонстрационный канал.
        func list() async throws -> [String] { ["preview-channel"] }

        /// Превью не отправляет изменения.
        func call(_ method: String, _ path: String, _ body: [String: Any]?) async throws -> [String: Any] { [:] }
    }
}
#endif
