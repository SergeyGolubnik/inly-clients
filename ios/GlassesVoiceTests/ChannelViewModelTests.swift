import UIKit
import XCTest
@testable import GlassesVoice

@MainActor
final class ChannelViewModelTests: XCTestCase {
    func testSubscriberCannotPublish() async throws {
        let (model, backend) = try await makeModel(role: .subscriber)
        XCTAssertFalse(model.canPost)
        _ = await model.send("Not a post")
        XCTAssertTrue(backend.created.isEmpty)
    }

    func testOwnerSendsPostThroughCore() async throws {
        let (model, backend) = try await makeModel(role: .owner)
        let sent = await model.send("  News today  ")
        XCTAssertTrue(sent)
        XCTAssertEqual(backend.created.count, 1)
        XCTAssertNil(backend.created.first?.parentID)
        XCTAssertNotEqual(backend.created.first?.body, "News today")
        XCTAssertEqual(model.posts.first?.text, "News today")
    }

    func testEditingUpdatesTheSamePost() async throws {
        let (model, backend) = try await makeModel(role: .owner)
        _ = await model.send("Original")
        let post = try XCTUnwrap(model.posts.first)
        model.beginEdit(post)
        let edited = await model.send("Updated")
        XCTAssertTrue(edited)
        XCTAssertEqual(backend.created.count, 1)
        XCTAssertEqual(model.posts.first?.id, post.id)
        XCTAssertEqual(model.posts.first?.text, "Updated")
        XCTAssertNotNil(model.posts.first?.editedAt)
        XCTAssertNil(model.editingID)
    }

    func testCreateSheetModelCreatesChannelWithEpochKey() async {
        let server = FakeGroupsServer()
        let groups = GroupsService(backend: server, engine: nil, fileURL: nil)
        let keys = ChannelKeyStore(secure: InMemorySecureStore())
        let channels = ChannelService(backend: TestChannelsBackend(), groups: groups, keys: ChannelKeyChannel(store: keys),
                                      store: ChannelPostStore(directory: nil), secure: nil)
        let defaults = UserDefaults(suiteName: "ChannelViewModelTests")!
        let communication = CommunicationService(backend: FakeCommunicationBackend(), store: ContactsStore(defaults: defaults))
        var createdID: String?
        let model = GroupCreateViewModel(communication: communication, groups: groups, channels: channels) { createdID = $0 }
        model.next()
        model.isChannel = true
        model.title = " News "
        await model.create()
        XCTAssertEqual(server.lastTitle, "News")
        XCTAssertEqual(createdID, FakeGroupsServer.groupID)
        XCTAssertTrue(keys.has(FakeGroupsServer.groupID, 1))
    }

    func testRepeatedReactionRemovesIt() async throws {
        let (model, backend) = try await makeModel(role: .admin)
        _ = await model.send("News today")
        let post = try XCTUnwrap(model.posts.first)
        await model.react(post, emoji: "👍")
        XCTAssertEqual(model.posts.first?.myReaction, "👍")
        // Even a captured row from before the first reaction must use the current selection.
        await model.react(post, emoji: "👍")
        XCTAssertEqual(backend.reactionRequests, ["👍", nil])
        XCTAssertNil(model.posts.first?.myReaction)
    }

    func testCommentsOffServerFailureIsShownInThread() async throws {
        let (model, backend) = try await makeModel(role: .subscriber, comments: true)
        backend.rejectsComments = true
        let sent = await model.sendComment("Hi", parentID: "parent")
        XCTAssertFalse(sent)
        XCTAssertEqual(model.commentError, L10n.Channels.errorCommentsOff)
        XCTAssertNil(model.errorText)
    }

    func testSubscriberCanSendCommentWhenEnabled() async throws {
        let (model, backend) = try await makeModel(role: .subscriber, comments: true)
        let sent = await model.sendComment("Hi", parentID: "parent")
        XCTAssertTrue(sent)
        XCTAssertEqual(backend.created.first?.parentID, "parent")
        XCTAssertEqual(model.replies(to: "parent").first?.text, "Hi")
        XCTAssertTrue(model.posts.isEmpty)
    }

    /// Под удалённым постом чужие ответы читаются, новый не отправляется; пустая ветка закрыта (ERR-0363).
    func testDeletedPostThreadIsReadOnly() async throws {
        let (model, backend) = try await makeModel(role: .subscriber, comments: true)
        for (num, count) in [(1, 1), (2, 0)] {
            var post = ChannelPostDTO(id: "post-\(num)", clientID: "c\(num)", num: num, seq: num, authorMemberID: "gone",
                                      parentID: nil, ep: 1, body: nil, attachmentIDs: [], createdAt: 1)
            post.deletedAt = 2
            post.commentCount = count
            backend.created.append(post)
        }
        backend.created.append(ChannelPostDTO(id: "reply", clientID: "r", num: 3, seq: 3, authorMemberID: "other",
                                              parentID: "post-1", ep: 1, body: "", attachmentIDs: [], createdAt: 3))
        await model.load()
        let kept = try XCTUnwrap(model.posts.first { $0.id == "post-1" })
        let empty = try XCTUnwrap(model.posts.first { $0.id == "post-2" })
        model.openComments(empty)
        XCTAssertNil(model.openThread)
        model.openComments(kept)
        XCTAssertEqual(model.openThread?.id, "post-1")
        XCTAssertEqual(model.replies(to: "post-1").map(\.id), ["reply"])
        let sent = await model.sendComment("Hi", parentID: "post-1")
        XCTAssertFalse(sent)
        XCTAssertEqual(backend.created.count, 3)
    }

    func testLoadSyncsAndMarksOnlyLatestPostRead() async throws {
        let (model, backend) = try await makeModel(role: .owner, comments: true)
        let post = try await backend.create(FakeGroupsServer.groupID, clientID: "post", ep: 1, body: "",
                                            parentID: nil, attachmentIDs: nil)
        _ = try await backend.create(FakeGroupsServer.groupID, clientID: "comment", ep: 1, body: "",
                                     parentID: post.id, attachmentIDs: nil)
        await model.load()
        XCTAssertEqual(model.posts.map(\.id), [post.id])
        XCTAssertEqual(backend.readRequests, [post.num])
    }

    /// Пост без имени подписан названием канала, а не «Участник».
    func testPostWithoutNameShowsChannelTitle() async throws {
        let (model, _) = try await makeModel(role: .owner)
        _ = await model.send("News today")
        let post = try XCTUnwrap(model.posts.first)
        XCTAssertNil(post.authorName)
        XCTAssertEqual(model.authorName(for: post), "News")
        XCTAssertNotEqual(model.authorName(for: post), L10n.Channels.postAuthor)
    }

    /// Имя автора из содержимого поста важнее названия канала.
    func testPostWithNameKeepsAuthorName() async throws {
        let (model, _) = try await makeModel(role: .owner)
        let post = ChannelPost(id: "named", num: 1, seq: 1, authorMemberID: "me", parentID: nil, ep: 1,
                               createdAt: Date(), editedAt: nil, deleted: false, pinned: false, commentCount: 0, views: 0,
                               reactions: [:], myReaction: nil, text: "Hi", attachment: nil, sticker: nil,
                               linkPreview: nil, authorName: "Anna", replyTo: nil, locked: false, mine: true)
        XCTAssertEqual(model.authorName(for: post), "Anna")
    }

    /// Комментарий: имя из содержимого, без него и без участника — «Автор»; кнопка отложенного — «Запланировать» (C-0074).
    func testCommentAuthorUsesWrittenNameThenFallback() async throws {
        let (model, _) = try await makeModel(role: .owner)
        func comment(_ name: String?, mine: Bool = false) -> ChannelPost {
            ChannelPost(id: "c", num: 2, seq: 2, authorMemberID: "unknown", parentID: "p", ep: 1,
                        createdAt: Date(), editedAt: nil, deleted: false, pinned: false, commentCount: 0, views: 0,
                        reactions: [:], myReaction: nil, text: "Hi", attachment: nil, sticker: nil,
                        linkPreview: nil, authorName: name, replyTo: nil, locked: false, mine: mine)
        }
        XCTAssertEqual(model.commentAuthor(for: comment("Kira")), "Kira")
        XCTAssertEqual(model.commentAuthor(for: comment("Kira", mine: true)), L10n.Groups.memberMe, "own comment — «You» (C-0076)")
        XCTAssertEqual(model.commentAuthor(for: comment(nil)), L10n.Channels.postAuthor)
        XCTAssertEqual(Localizer.string("chat.schedule.confirm", language: "ru"), "Запланировать")
    }

    /// Строка канала в списке чатов: свежесть по последнему посту, если он новее сообщений (C-0076).
    func testChannelRowActivityFollowsLastPost() {
        let group = ChatGroup(id: "ch", title: "News", photoVersion: nil, myRole: .subscriber, myMemberID: "me",
                              joinApproval: false, muted: false, memberCount: 2, createdAt: Date(), kind: .channel,
                              comments: false, subscriberCount: 1, channelEp: 1)
        let post = Date(timeIntervalSince1970: 1_800_000_000)
        XCTAssertEqual(ContactRowModel(group: group, lastPostAt: post).lastActivity, post)
        XCTAssertNil(ContactRowModel(group: group).lastActivity)
    }

    /// Запасная подпись для комментариев — «Автор» / Author / Autor.
    func testCommentAuthorFallbackIsAuthor() {
        XCTAssertEqual(Localizer.string("channels.post.author", language: "ru"), "Автор")
        XCTAssertEqual(Localizer.string("channels.post.author", language: "en"), "Author")
        XCTAssertEqual(Localizer.string("channels.post.author", language: "de"), "Autor")
        XCTAssertEqual(L10n.Channels.postAuthor, Localizer.string("channels.post.author", language: Localizer.languageCode))
    }

    /// Фото + текст: подготовка, загрузка вложения и пост с attachmentID.
    func testPhotoAndTextUploadAndSendAttachment() async throws {
        let built = try await makeModelWithMedia(role: .owner)
        built.model.setPhoto(data: photoData())
        XCTAssertNotNil(built.model.photoPreview)
        let sent = await built.model.send("  News today  ")
        XCTAssertTrue(sent)
        XCTAssertEqual(built.attachments.created.count, 1)
        XCTAssertEqual(built.attachments.created.first?.attachment.kind, .image)
        XCTAssertEqual(built.attachments.created.first?.attachment.mime, "image/jpeg")
        XCTAssertEqual(built.attachments.parts.reduce(0, +), built.attachments.created.first?.attachment.size)
        XCTAssertEqual(built.backend.created.count, 1)
        XCTAssertEqual(built.backend.sentAttachmentIDs.first, [built.attachments.lastID])
        let post = try XCTUnwrap(built.model.posts.first)
        XCTAssertEqual(post.text, "News today")
        XCTAssertEqual(post.attachment?.id, built.attachments.lastID)
        XCTAssertEqual(post.attachment?.mime, "image/jpeg")
        XCTAssertNil(built.model.photoPreview)
    }

    /// Пост только из фото — без текста.
    func testPhotoOnlyPostAllowed() async throws {
        let built = try await makeModelWithMedia(role: .owner)
        built.model.setPhoto(data: photoData())
        let sent = await built.model.send("   ")
        XCTAssertTrue(sent)
        let post = try XCTUnwrap(built.model.posts.first)
        XCTAssertNil(post.text)
        XCTAssertEqual(post.attachment?.mime, "image/jpeg")
    }

    /// Ошибка загрузки фото: текст ошибки, поста нет, фото остаётся для повтора.
    func testPhotoUploadFailureShowsErrorAndNoPost() async throws {
        let built = try await makeModelWithMedia(role: .owner)
        built.attachments.failUpload = true
        built.model.setPhoto(data: photoData())
        let sent = await built.model.send("News today")
        XCTAssertFalse(sent)
        XCTAssertEqual(built.model.errorText, L10n.Channels.photoError)
        XCTAssertEqual(L10n.Channels.photoError, Localizer.string("channels.photo.error", language: "ru"))
        XCTAssertTrue(built.backend.created.isEmpty)
        XCTAssertTrue(built.model.posts.isEmpty)
        XCTAssertNotNil(built.model.photoPreview)
        XCTAssertFalse(built.model.isUploadingPhoto)
    }

    /// Фото ленты скачивается один раз и кэшируется в модели.
    func testMediaCachedAndDeduplicated() async throws {
        let built = try await makeModelWithMedia(role: .owner)
        let id = "aaaaaaaa-0000-0000-0000-000000000099"
        built.attachments.putKey(id, size: 100)
        built.attachments.files[id] = photoData()
        let attachment = ChannelAttachment(id: id, mime: "image/jpeg", name: nil, size: 100)
        await withTaskGroup(of: Void.self) { group in
            group.addTask { await built.model.loadMedia(attachment) }
            group.addTask { await built.model.loadMedia(attachment) }
            await group.waitForAll()
        }
        XCTAssertEqual(built.attachments.downloads, [id])
        XCTAssertNotNil(built.model.mediaImage(for: attachment))
        await built.model.loadMedia(attachment)
        XCTAssertEqual(built.attachments.downloads, [id])
    }

    /// Правка текста сохраняет вложение поста (ядро не меняем).
    func testEditingPostKeepsPhotoAttachment() async throws {
        let built = try await makeModelWithMedia(role: .owner)
        built.model.setPhoto(data: photoData())
        _ = await built.model.send("Original")
        let post = try XCTUnwrap(built.model.posts.first)
        built.model.beginEdit(post)
        let edited = await built.model.send("Updated")
        XCTAssertTrue(edited)
        XCTAssertEqual(built.backend.created.count, 1)
        XCTAssertEqual(built.model.posts.first?.text, "Updated")
        XCTAssertEqual(built.model.posts.first?.attachment?.id, post.attachment?.id)
    }

    /// Смена выбора и крестик удаляют прежний временный файл.
    func testNewPhotoReplacesOldFileAndRemovePhoto() async throws {
        let built = try await makeModelWithMedia(role: .owner)
        built.model.setPhoto(data: photoData())
        XCTAssertEqual(try FileManager.default.contentsOfDirectory(atPath: built.files.directory.path).count, 1)
        built.model.setPhoto(data: photoData())
        XCTAssertEqual(try FileManager.default.contentsOfDirectory(atPath: built.files.directory.path).count, 1)
        built.model.removePhoto()
        XCTAssertNil(built.model.photoPreview)
        XCTAssertEqual(try FileManager.default.contentsOfDirectory(atPath: built.files.directory.path).count, 0)
    }

    /// Отмена строки при скролле не теряет скачивание; повторное появление не качает снова.
    func testMediaLoadCompletesAfterRowCancellationAndReusesResult() async throws {
        let built = try await makeModelWithMedia(role: .owner)
        let id = "aaaaaaaa-0000-0000-0000-000000000098"
        built.attachments.putKey(id, size: 100)
        built.attachments.files[id] = photoData()
        let attachment = ChannelAttachment(id: id, mime: "image/jpeg", name: nil, size: 100)
        built.attachments.holdDownloads = true
        let row = Task { await built.model.loadMedia(attachment) }
        while built.attachments.downloads.isEmpty { await Task.yield() }
        row.cancel()
        built.attachments.releaseDownloads()
        await row.value
        XCTAssertNotNil(built.model.mediaImage(for: attachment))
        XCTAssertFalse(built.model.mediaFailed(for: attachment))
        XCTAssertEqual(built.attachments.downloads, [id])
        await built.model.loadMedia(attachment)
        XCTAssertEqual(built.attachments.downloads, [id])
        XCTAssertNotNil(built.model.mediaImage(for: attachment))
    }

    /// Правка во время отправки не меняет состояние и не удаляет отправляемый файл.
    func testBeginEditDuringActionDoesNotChangeStateOrDeletePhoto() async throws {
        let built = try await makeModelWithMedia(role: .owner)
        _ = await built.model.send("Original")
        let post = try XCTUnwrap(built.model.posts.first)
        built.model.setPhoto(data: photoData())
        XCTAssertNotNil(built.model.photoPreview)
        let filesBefore = try FileManager.default.contentsOfDirectory(atPath: built.files.directory.path)
        built.attachments.holdUploads = true
        let sending = Task { await built.model.send("With photo") }
        while built.attachments.uploadWaiters.isEmpty { await Task.yield() }
        XCTAssertTrue(built.model.isActing)
        built.model.beginEdit(post)
        XCTAssertNil(built.model.editingID)
        XCTAssertNotNil(built.model.photoPreview)
        XCTAssertEqual(try FileManager.default.contentsOfDirectory(atPath: built.files.directory.path), filesBefore)
        built.attachments.releaseUploads()
        let sent = await sending.value
        XCTAssertTrue(sent)
        XCTAssertEqual(built.backend.created.count, 2)
    }

    /// Подготовленное фото нового черновика остаётся при входе в правку и выходе из неё.
    func testEditKeepsPreparedPhotoDraft() async throws {
        let built = try await makeModelWithMedia(role: .owner)
        _ = await built.model.send("Original")
        let post = try XCTUnwrap(built.model.posts.first)
        built.model.setPhoto(data: photoData())
        XCTAssertNotNil(built.model.photoPreview)
        let filesBefore = try FileManager.default.contentsOfDirectory(atPath: built.files.directory.path)
        built.model.beginEdit(post)
        XCTAssertEqual(built.model.editingID, post.id)
        XCTAssertNotNil(built.model.photoPreview)
        XCTAssertEqual(try FileManager.default.contentsOfDirectory(atPath: built.files.directory.path), filesBefore)
        built.model.cancelEdit()
        XCTAssertNil(built.model.editingID)
        XCTAssertNotNil(built.model.photoPreview)
        XCTAssertEqual(try FileManager.default.contentsOfDirectory(atPath: built.files.directory.path), filesBefore)
        built.model.beginEdit(post)
        let saved = await built.model.send("Updated")
        XCTAssertTrue(saved)
        XCTAssertNil(built.model.editingID)
        XCTAssertNotNil(built.model.photoPreview)
        XCTAssertEqual(try FileManager.default.contentsOfDirectory(atPath: built.files.directory.path), filesBefore)
    }

    /// Строки фото в постах канала есть на всех языках.
    func testPhotoStringsLocalized() {
        XCTAssertEqual(Localizer.string("channels.photo.attach", language: "ru"), "Прикрепить фото")
        XCTAssertEqual(Localizer.string("channels.photo.attach", language: "en"), "Attach photo")
        XCTAssertEqual(Localizer.string("channels.photo.attach", language: "de"), "Foto anhängen")
        XCTAssertEqual(Localizer.string("channels.photo.title", language: "ru"), "Фото")
        XCTAssertEqual(Localizer.string("channels.photo.title", language: "en"), "Photo")
        XCTAssertEqual(Localizer.string("channels.photo.title", language: "de"), "Foto")
        XCTAssertEqual(Localizer.string("channels.photo.error", language: "ru"), "Не удалось загрузить фото")
        XCTAssertEqual(Localizer.string("channels.photo.error", language: "en"), "Couldn’t load the photo")
        XCTAssertEqual(Localizer.string("channels.photo.error", language: "de"), "Foto konnte nicht geladen werden")
        XCTAssertEqual(L10n.Channels.photoAttach, Localizer.string("channels.photo.attach", language: Localizer.languageCode))
        XCTAssertEqual(L10n.Channels.photoTitle, Localizer.string("channels.photo.title", language: Localizer.languageCode))
        XCTAssertEqual(L10n.Channels.photoError, Localizer.string("channels.photo.error", language: Localizer.languageCode))
    }

    private func makeModel(role: GroupRole, comments: Bool = false) async throws -> (ChannelViewModel, TestChannelsBackend) {
        let built = try await makeModelWithMedia(role: role, comments: comments)
        return (built.model, built.backend)
    }

    private func makeModelWithMedia(role: GroupRole, comments: Bool = false) async throws
        -> (model: ChannelViewModel, backend: TestChannelsBackend, attachments: FakeChannelAttachments,
            files: AttachmentFiles, secure: InMemorySecureStore) {
        let server = FakeGroupsServer()
        let id = FakeGroupsServer.groupID
        let group = ChatGroup(id: id, title: "News", photoVersion: nil, myRole: role, myMemberID: "me",
                              joinApproval: false, muted: false, memberCount: 2, createdAt: Date(), kind: .channel,
                              comments: comments, subscriberCount: 1, channelEp: 1)
        server.entry = GroupEntry(group: group, members: [])
        let groups = GroupsService(backend: server, engine: nil, fileURL: nil)
        try await groups.refresh(id)
        let backend = TestChannelsBackend()
        let keys = ChannelKeyStore(secure: InMemorySecureStore())
        keys.put(id, [1: Data(0..<32)])
        let secure = InMemorySecureStore()
        let channels = ChannelService(backend: backend, groups: groups, keys: ChannelKeyChannel(store: keys),
                                      store: ChannelPostStore(directory: nil), secure: secure)
        let attachments = FakeChannelAttachments()
        attachments.secure = secure
        channels.attachments = attachments
        channels.mediaDirectory = FileManager.default.temporaryDirectory.appendingPathComponent("ChannelMedia-\(UUID().uuidString)")
        let files = AttachmentFiles(directory: FileManager.default.temporaryDirectory.appendingPathComponent("ChannelFiles-\(UUID().uuidString)"))
        let model = ChannelViewModel(groupID: id, channels: channels, groups: groups, files: files)
        return (model, backend, attachments, files, secure)
    }

    /// JPEG для тестов фото.
    private func photoData() -> Data {
        let renderer = UIGraphicsImageRenderer(size: CGSize(width: 24, height: 16))
        let image = renderer.image { context in
            UIColor.systemRed.setFill()
            context.fill(CGRect(x: 0, y: 0, width: 24, height: 16))
        }
        return image.jpegData(compressionQuality: 0.8) ?? Data()
    }
}

@MainActor
private final class TestChannelsBackend: ChannelsBackend {
    var created: [ChannelPostDTO] = []
    var sentAttachmentIDs: [[String]] = []
    var reactionRequests: [String?] = []
    var readRequests: [Int] = []
    var rejectsComments = false

    func posts(_ groupID: String, after: Int, limit: Int) async throws -> ([ChannelPostDTO], Bool) {
        (created.filter { $0.seq > after }, false)
    }

    func create(_ groupID: String, clientID: String, ep: Int, body: String, parentID: String?,
                attachmentIDs: [String]?) async throws -> ChannelPostDTO {
        if rejectsComments, parentID != nil { throw GroupFailure.commentsOff }
        sentAttachmentIDs.append(attachmentIDs ?? [])
        let num = created.count + 1
        let post = ChannelPostDTO(id: "post-\(num)", clientID: clientID, num: num, seq: num, authorMemberID: "me",
                                  parentID: parentID, ep: ep, body: body, attachmentIDs: attachmentIDs ?? [],
                                  createdAt: Int(Date().timeIntervalSince1970))
        created.append(post)
        return post
    }

    func react(_ groupID: String, postID: String, emoji: String?) async throws -> ChannelPostDTO {
        guard var post = created.first(where: { $0.id == postID }) else { throw GroupFailure.notFound }
        reactionRequests.append(emoji)
        post.myReaction = emoji
        post.reactions = emoji.map { [$0: 1] } ?? [:]
        return post
    }

    func edit(_ groupID: String, postID: String, ep: Int, body: String) async throws -> ChannelPostDTO {
        guard let index = created.firstIndex(where: { $0.id == postID }) else { throw GroupFailure.notFound }
        let seq = (created.map(\.seq).max() ?? 0) + 1
        created[index].seq = seq
        created[index].ep = ep
        created[index].body = body
        created[index].editedAt = 42
        return created[index]
    }
    func delete(_ groupID: String, postID: String) async throws -> ChannelPostDTO { throw GroupFailure.other }
    func pin(_ groupID: String, postID: String, pinned: Bool) async throws -> ChannelPostDTO { throw GroupFailure.other }
    func read(_ groupID: String, num: Int) async throws { readRequests.append(num) }
    func epoch(_ groupID: String, ep: Int) async throws -> Int { ep }
    func requestKey(_ groupID: String) async throws {}
    func keyRequests(_ groupID: String) async throws -> [String] { [] }
    func clearKeyRequests(_ groupID: String, _ memberIDs: [String]) async throws {}
}

@MainActor
private final class FakeChannelAttachments: ChannelAttachmentsBackend {
    var created: [AttachmentUpload] = []
    var parts: [Int] = []
    var downloads: [String] = []
    var files: [String: Data] = [:]
    var failUpload = false
    var lastID = ""
    var secure: SecureStoring?
    var holdDownloads = false
    var downloadWaiters: [CheckedContinuation<Void, Never>] = []
    var holdUploads = false
    var uploadWaiters: [CheckedContinuation<Void, Never>] = []
    private var expected = 0
    private var received = 0

    func createAttachment(_ upload: AttachmentUpload) async throws -> AttachmentSlot {
        created.append(upload)
        expected = upload.attachment.size
        received = 0
        lastID = String(format: "aaaaaaaa-0000-0000-0000-%012d", created.count)
        putKey(lastID, mime: upload.attachment.mime, name: upload.attachment.name, size: upload.attachment.size)
        return AttachmentSlot(id: lastID, partBytes: 1024 * 1024)
    }

    func uploadAttachmentPart(id: String, index: Int, data: Data) async throws -> Bool {
        if holdUploads {
            await withCheckedContinuation { uploadWaiters.append($0) }
        }
        if failUpload { throw GroupFailure.other }
        parts.append(data.count)
        received += data.count
        return received >= expected
    }

    func downloadAttachment(id: String) async throws -> Data {
        downloads.append(id)
        if holdDownloads {
            await withCheckedContinuation { downloadWaiters.append($0) }
        }
        if Task.isCancelled { throw CancellationError() }
        guard let data = files[id] else { throw GroupFailure.other }
        return data
    }

    /// Отпустить ожидающие скачивания (фейк).
    func releaseDownloads() {
        holdDownloads = false
        let waiters = downloadWaiters
        downloadWaiters = []
        waiters.forEach { $0.resume() }
    }

    /// Отпустить ожидающие загрузки частей (фейк).
    func releaseUploads() {
        holdUploads = false
        let waiters = uploadWaiters
        uploadWaiters = []
        waiters.forEach { $0.resume() }
    }

    func putKey(_ id: String, mime: String = "image/jpeg", name: String? = nil, size: Int = 0) {
        let key = E2eAttachmentKey(id: id, key: Data(repeating: 7, count: 32).base64EncodedString(), mime: mime,
                                   name: name, size: size, chunk: 1024 * 1024)
        guard let data = try? JSONEncoder().encode(key), let text = String(data: data, encoding: .utf8) else { return }
        secure?.set(text, for: "e2e.att.\(id)")
    }
}
