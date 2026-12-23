//
//  AlbumsTests.swift
//  Inly · Тесты сообщений
//
//  Что делает: проверяет слияние правок альбомов, копии для новичка, очередь с файлом, предел истории и перенос.
//  Зачем: правила должны совпадать с Kotlin (GroupAlbumsTest, AlbumSyncTest), иначе у семьи будут разные альбомы.
//  Связи: GroupAlbums, Album, MessagesStore, MessagesService+Albums, HistoryReader, ADR-107.
//

import XCTest
@testable import GlassesVoice

/// Альбомы группы без сети и после синхронизации.
@MainActor
final class AlbumsTests: XCTestCase {
    /// Чат тестовой группы.
    private let chat = GroupChat.key("11111111-1111-1111-1111-111111111111")
    /// Новый альбом.
    private let create = AlbumChange.create(" Дача ")
    /// Id трёх фото.
    private let ids = (0..<3).map { _ in AlbumChange.newID() }
    /// Папка файлов теста.
    private var files: AttachmentFiles!

    /// Своя папка у каждого теста.
    override func setUp() async throws {
        files = AttachmentFiles(directory: FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString))
    }

    /// Файлы теста стираются.
    override func tearDown() async throws { files.removeAll() }

    /// Вложение-фото.
    private func image(_ file: String?) -> ChatAttachment {
        ChatAttachment(kind: .image, mime: "image/jpeg", size: 3, localFile: file)
    }

    /// Фото чата с файлом на устройстве.
    private func photo(_ id: String, at: TimeInterval, file: String? = "a.jpg", outgoing: Bool = false) -> ChatMessage {
        ChatMessage(id: id, contactID: chat, outgoing: outgoing, createdAt: Date(timeIntervalSince1970: at), attachment: image(file))
    }

    /// Строка истории с действием.
    private func row(_ change: AlbumChange, at: TimeInterval = 10, _ attachment: ChatAttachment? = nil) -> ChatMessage {
        ChatMessage(id: change.op, contactID: chat, outgoing: false, createdAt: Date(timeIntervalSince1970: at),
                    attachment: attachment, alb: change)
    }

    /// Действие с заданным порядком.
    private func change(_ rev: Int, _ op: Int, album: String? = nil, _ fill: (inout AlbumChange) -> Void) -> AlbumChange {
        var result = AlbumChange(id: album ?? create.id, op: "00000000-0000-4000-8000-0000000000" + String(format: "%02d", op), rev: rev)
        fill(&result)
        return result
    }

    /// Записывает файл фото.
    private func file() throws -> String { try files.write(Data([1, 2, 3]), extension: "jpg") }

    /// Одновременные добавления складываются, изъятие касается только своего фото, порядок прихода не важен.
    func testConcurrentEditsMergeAndRemovalWins() {
        let rows = [
            row(create), row(change(2, 1) { $0.add = [ids[0], ids[1]] }), row(change(2, 2) { $0.add = [ids[2]] }),
            row(change(2, 3) { $0.name = "Море" }), row(change(3, 1) { $0.drop = [ids[0]] }),
        ]
        let photos = ids.enumerated().map { photo($1, at: TimeInterval($0 + 1)) }
        for order in [rows, rows.reversed(), rows + rows] {
            let album = GroupAlbums.from(order + photos).albums.first
            XCTAssertEqual(album?.name, "Море")
            XCTAssertEqual(album?.photos.map(\.id), [ids[2], ids[1]])
            XCTAssertEqual(album?.rev, 3)
        }
        let again = row(change(4, 1) { $0.add = [ids[0]] })
        XCTAssertEqual(GroupAlbums.from(rows + photos + [again]).albums.first?.photos.count, 3)
        XCTAssertTrue(GroupAlbums.from(rows + photos + [row(change(2, 9) { $0.removed = true })]).albums.isEmpty)
    }

    /// Удалённое у всех не видно даже при наличии копии. Копия раньше своего добавления ждёт.
    func testDeletedOriginalHidesCopy() throws {
        let copy = row(change(3, 3) { ($0.copy, $0.at) = (ids[0], 1) }, at: 20, image("c.jpg"))
        let live = [row(create), row(change(2, 1) { $0.add = [ids[0]] }), copy]
        XCTAssertEqual(GroupAlbums.from(live).albums.first?.photos.first?.localFile, "c.jpg")
        XCTAssertTrue(GroupAlbums.staleCopies(live).isEmpty)
        var original = photo(ids[0], at: 1, file: nil)
        original.deleted = true
        XCTAssertEqual(GroupAlbums.from(live + [original]).albums.first?.photos, [])
        XCTAssertEqual(GroupAlbums.staleCopies(live + [original]), [copy.id])
        let drop = try XCTUnwrap(GroupAlbums.dropEverywhere(live, ids[0]).first)
        XCTAssertEqual(drop.rev, 4)
        XCTAssertEqual(GroupAlbums.staleCopies(live + [row(drop)]), [copy.id])
        XCTAssertTrue(GroupAlbums.staleCopies([row(create), copy]).isEmpty)
    }

    /// Новичку уходят прежние действия дословно и копии только прежних фото; второй раз — ничего.
    func testMissingForNewMember() throws {
        let add = change(2, 1) { $0.add = ids }
        let drop = change(3, 2) { $0.drop = [ids[1]] }
        let history = [photo(ids[0], at: 1), photo(ids[1], at: 2), photo(ids[2], at: 60)] + [create, add, drop].map { row($0) }
        let share = GroupAlbums.missing(history, joinedAt: 50)
        XCTAssertEqual(share.changes, [create, drop, add])
        XCTAssertEqual(share.copies.map(\.change.copy), [ids[0]])
        let copy = try XCTUnwrap(share.copies.first?.change)
        XCTAssertNotNil(copy.complete(hasFile: true))
        XCTAssertNil(copy.complete(hasFile: false))
        let sent = share.changes.map { row($0, at: 70) } + [row(copy, at: 71, image("c.jpg"))]
        XCTAssertTrue(GroupAlbums.missing(history + sent, joinedAt: 50).isEmpty)
        XCTAssertTrue(GroupAlbums.missing([photo(ids[0], at: 1, file: nil), row(create), row(add)], joinedAt: 50).copies.isEmpty)
    }

    /// Единый формат из groups.md, границы контракта и пачки.
    func testFormatAndBounds() throws {
        let json = """
        {"g":"g","svc":"album","alb":{"id":"73e06256-7eaa-494b-9a26-137a15cec480",
        "op":"63fc7fea-53be-4b13-90f4-4b870ba18cab","rev":1,"name":"Дача"}}
        """
        let parsed = try XCTUnwrap(JSONDecoder().decode(E2eContent.self, from: Data(json.utf8)).alb)
        XCTAssertEqual(parsed.name, "Дача")
        let object = try XCTUnwrap(JSONSerialization.jsonObject(with: JSONEncoder().encode(parsed)) as? [String: Any])
        XCTAssertEqual(Set(object.keys), ["id", "op", "rev", "name"])
        XCTAssertEqual(create.normalized?.name, "Дача")
        let bad = [
            change(2, 1) { ($0.name, $0.add) = ("A", ids) }, change(1, 1) { $0.add = ids }, change(1, 1) { $0.name = " " },
            change(2, 1) { $0.add = [] }, change(2, 1) { $0.add = [ids[0], ids[0]] }, change(2, 1) { $0.copy = ids[0] },
            change(2, 1) { $0.removed = false }, change(2, 1) { $0.drop = [ids[0].uppercased()] }, change(2, 1) { _ in },
            change(1, 1) { $0.name = String(repeating: "🍐", count: 61) },
        ]
        for item in bad { XCTAssertNil(item.normalized) }
        let album = Album(id: create.id, name: "Дача", photos: [], rev: 1)
        XCTAssertNil(album.rename(" Дача "))
        let parts = album.add((0..<120).map { _ in AlbumChange.newID() })
        XCTAssertEqual(parts.map(\.rev), [2, 3, 4])
        XCTAssertTrue(parts.allSatisfy { $0.normalized != nil } && album.remove().normalized != nil)
        // В альбом годятся только обычные отправленные фото без таймера.
        var timed = photo(ids[1], at: 2)
        timed.disappearS = 60
        var document = photo(ids[2], at: 3)
        document.attachment = ChatAttachment(kind: .file, mime: "image/jpeg", size: 1)
        XCTAssertEqual(GroupAlbums.candidates([photo(ids[0], at: 1), timed, document], for: album).map(\.id), [ids[0]])
    }

    /// Копия ждёт сеть вместе с файлом, уходит тихо с прежним ключом, а лишний файл стирается.
    func testCopyQueue() async throws {
        let name = try file()
        let store = MessagesStore(fileURL: nil, files: files)
        let backend = FakeMessagesBackend()
        backend.sendFailure = .network("offline")
        let service = MessagesService(backend: backend, store: store)
        defer { service.cleaner.stop() }
        let original = photo(ids[0], at: 1, file: name)
        for item in [original, row(create), row(change(2, 1) { $0.add = [ids[0]] })] { store.insert(item) }
        await service.shareAlbums(GroupAlbums.missing(store.messages(for: chat), joinedAt: 50), to: chat) { true }
        let pending = try XCTUnwrap(store.messages(for: chat).last)
        let spare = try XCTUnwrap(pending.attachment?.localFile)
        XCTAssertNotEqual(spare, name)
        XCTAssertTrue(GroupAlbums.from(store.messages(for: chat)).pending)
        backend.sendFailure = nil
        await service.resendPending()
        let sent = try XCTUnwrap(backend.sent.last)
        XCTAssertEqual(sent.clientID, pending.clientID)
        XCTAssertEqual(sent.alb?.copy, ids[0])
        XCTAssertNotNil(sent.attachmentID)
        XCTAssertEqual(sent.body["silent"] as? Bool, true)
        XCTAssertNil(sent.body["alb"])
        XCTAssertFalse(FileManager.default.fileExists(atPath: files.url(for: spare).path))
        XCTAssertTrue(FileManager.default.fileExists(atPath: files.url(for: name).path))
        XCTAssertFalse(GroupAlbums.from(store.messages(for: chat)).pending)
        XCTAssertNil(store.lastMessage(for: chat)?.alb)
        // Личный чат и копия без фото не отправляются.
        let count = backend.sent.count
        await service.changeAlbum(create, to: "personal")
        await service.changeAlbum(try XCTUnwrap(sent.alb), to: chat)
        XCTAssertEqual(backend.sent.count, count)
        // Фото удалили у всех: альбомы получают изъятие.
        store.insert(photo(ids[1], at: 2, file: nil, outgoing: true))
        store.insert(row(change(2, 2) { $0.add = [ids[1]] }))
        await service.deleteForEveryone(messageID: ids[1], contactID: chat)
        XCTAssertEqual(backend.sent.last?.alb?.drop, [ids[1]])
    }

    /// Файл копии стёрли очисткой: очередь не держит её вечно.
    func testCopyWithoutFileLeavesQueue() async throws {
        let store = MessagesStore(fileURL: nil, files: files)
        let service = MessagesService(backend: FakeMessagesBackend(), store: store)
        defer { service.cleaner.stop() }
        let copy = change(3, 3) { ($0.copy, $0.at) = (ids[0], 1) }
        let failure = await service.changeAlbum(copy, to: chat, photo: image("gone.jpg"))
        XCTAssertEqual(failure?.code, MessagesService.attachmentMissing)
        XCTAssertTrue(store.messages(for: chat).isEmpty)
    }

    /// Копия принадлежит фото: удаление одного альбома не отнимает её у другого, а второго — стирает файл.
    func testCopyOutlivesItsAlbum() throws {
        let name = try file()
        let other = AlbumChange.create("Море")
        let store = MessagesStore(fileURL: nil, files: files)
        for item in [row(create), row(change(2, 1) { $0.add = [ids[0]] }), row(other),
                     row(change(2, 2, album: other.id) { $0.add = [ids[0]] }),
                     row(change(3, 3) { ($0.copy, $0.at) = (ids[0], 1) }, image(name)),
                     row(change(5, 4) { $0.removed = true })] { store.insert(item) }
        store.compactGroupData(chat)
        XCTAssertEqual(GroupAlbums.from(store.messages(for: chat)).albums.map { $0.photos.first?.localFile }, [name])
        store.insert(row(change(5, 5, album: other.id) { $0.removed = true }))
        store.compactGroupData(chat)
        XCTAssertEqual(store.messages(for: chat).count, 2)
        XCTAssertFalse(FileManager.default.fileExists(atPath: files.url(for: name).path))
    }

    /// Предел истории не вытесняет фото альбома, а соседнее старое вытесняет.
    func testAlbumPhotoSurvivesHistoryLimit() throws {
        let (name, spare) = (try file(), try file())
        let store = MessagesStore(fileURL: nil, files: files)
        for item in [photo(ids[0], at: 0, file: name), photo(ids[1], at: 0, file: spare), row(create),
                     row(change(2, 1) { $0.add = [ids[0]] })] { store.insert(item) }
        for index in 0..<MessagesTuning.maxMessagesPerChat {
            store.insert(ChatMessage(id: "m\(index)", contactID: chat, outgoing: true, text: "hi", createdAt: Date()))
        }
        XCTAssertEqual(GroupAlbums.from(store.messages(for: chat)).albums.first?.photos.first?.localFile, name)
        XCTAssertNil(store.message(id: ids[1], contactID: chat))
        XCTAssertFalse(FileManager.default.fileExists(atPath: files.url(for: spare).path))
        // Непрочитанное — только само фото, без действий альбома.
        XCTAssertEqual(store.unreadCount(for: chat), 1)
    }

    /// Пакет истории и диск сохраняют действия; копия без вложения и личный чат не принимаются.
    func testTransferAndStorage() throws {
        let folder = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString)
        defer { try? FileManager.default.removeItem(at: folder) }
        let url = folder.appendingPathComponent("history.json")
        let store = MessagesStore(fileURL: url)
        let copy = change(3, 3) { ($0.copy, $0.at) = (ids[0], 1) }
        let rows = [row(create), row(change(2, 1) { $0.add = [ids[0]] }), row(copy, image(nil))]
        rows.forEach(store.insert)
        store.flush()
        XCTAssertEqual(MessagesStore(fileURL: url).messages(for: chat).map(\.alb), rows.map(\.alb))
        for item in rows {
            let packed = HistoryUploader.json(item)
            XCTAssertEqual(HistoryReader.message(packed, contactID: chat)?.alb, item.alb)
            XCTAssertNil(HistoryReader.message(packed, contactID: "personal"))
        }
        XCTAssertNil(HistoryReader.message(HistoryUploader.json(row(copy)), contactID: chat))
        XCTAssertNil(HistoryReader.message(HistoryUploader.json(row(create, image(nil))), contactID: chat))
    }
}
