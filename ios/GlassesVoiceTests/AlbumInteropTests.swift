//
//  AlbumInteropTests.swift
//  Inly · Тесты · Альбомы
//
//  Что делает: проверяет обмен альбомами и фото между симулятором iOS и JVM через одноразовую группу на loopback.
//  Зачем: проверить настоящий libsignal, обе реализации формата и тихую доставку в обе стороны.
//  Связи: C-0116, SealedMessagesBackend, MessagesService, GroupAlbums. Без локального стенда тест пропускается.
//

import XCTest
@testable import GlassesVoice

/// Серверы стенда не должны перенаправлять запросы за пределы loopback.
private final class AlbumNoRedirect: NSObject, URLSessionTaskDelegate {
    /// Отказ от любых перенаправлений, в том числе при регистрации.
    func urlSession(_ session: URLSession, task: URLSessionTask, willPerformHTTPRedirection response: HTTPURLResponse,
                    newRequest request: URLRequest, completionHandler: @escaping (URLRequest?) -> Void) {
        completionHandler(nil)
    }
}

/// Одноразовый участник iOS. Он вступает позже: прежние фото ему открывает участник на JVM.
@MainActor
final class AlbumInteropTests: XCTestCase {
    /// Настоящие регистрации и конверты на двух фиксированных локальных адресах.
    func testAlbumsWithJVM() async throws {
        #if targetEnvironment(simulator)
        let config = URLSessionConfiguration.ephemeral
        config.urlCache = nil
        config.connectionProxyDictionary = [:]
        config.timeoutIntervalForResource = 10
        let session = URLSession(configuration: config, delegate: AlbumNoRedirect(), delegateQueue: nil)
        defer { session.invalidateAndCancel() }
        let code = try await invite(session)
        let prefix = "album.\(UUID().uuidString)"
        let identity = DeviceIdentity(keys: .init(deviceId: prefix + ".id", token: prefix + ".token", key: prefix + ".key"))
        defer { identity.forget() }
        let client = BackendSessionClient(baseURL: URL(string: "http://127.0.0.1:18838")!, appToken: "",
                                          urlSession: session, deviceStore: identity)
        let secure = E2eEngineTests.Memory()
        let engine = E2eEngine(store: E2eStore(secure: secure), backend: HTTPE2eKeysBackend(client: { client }))
        guard await engine.ready() else { return XCTFail("Не удалось зарегистрировать ключи на локальном сервере") }
        let groups = GroupsService(backend: HTTPGroupsBackend(client: { client }), engine: engine, fileURL: nil)
        guard case .joined(let groupID) = try await groups.join(code: code) else {
            return XCTFail("Тестовая группа ожидает одобрения")
        }
        let chat = GroupChat.key(groupID)
        let sealed = SealedMessagesBackend(inner: BackendMessagesService(client: { client }), engine: engine, secure: secure)
        sealed.groups = groups
        let files = AttachmentFiles(directory: FileManager.default.temporaryDirectory.appendingPathComponent(prefix))
        defer { files.removeAll() }
        let messages = MessagesService(backend: sealed, store: MessagesStore(fileURL: nil, files: files))
        messages.groups = groups
        defer { messages.deactivate() }

        // Новичок: действия прежние, а два старых фото пришли копиями и скачались.
        let shared = try await waitForUpdate(messages, chat: chat) { rows in
            GroupAlbums.from(rows).albums.first?.photos.filter { $0.localFile != nil }.count == 2
        }
        let album = try XCTUnwrap(GroupAlbums.from(shared).albums.first)
        XCTAssertEqual(album.name, "Lake")
        for photo in album.photos {
            let name = try XCTUnwrap(photo.localFile)
            XCTAssertEqual(try Data(contentsOf: files.url(for: name)).count, 3000)
            XCTAssertNotNil(photo.source?.alb?.copy)
        }
        // Своё фото и новое название.
        let own = try files.write(Data(repeating: 7, count: 700_000), extension: "jpg")
        let photo = ChatAttachment(kind: .image, mime: "image/jpeg", size: 700_000, width: 10, height: 10, localFile: own)
        guard await messages.send(attachment: photo, caption: "", to: chat) == nil,
              let sent = messages.store.lastMessage(for: chat) else { return XCTFail("Не ушло фото") }
        XCTAssertTrue(sent.canJoinAlbum)
        for change in album.add([sent.id]) + [try XCTUnwrap(album.rename("Sea"))] {
            guard await messages.changeAlbum(change, to: chat) == nil else { return XCTFail("Не ушёл альбом") }
        }
        // Другая сторона удаляет своё фото у всех: копия и её файл исчезают здесь.
        let dropped = try await waitForUpdate(messages, chat: chat) { rows in
            GroupAlbums.from(rows).albums.first?.photos.count == 2
        }
        let left = try XCTUnwrap(GroupAlbums.from(dropped).albums.first)
        XCTAssertEqual(left.name, "Sea")
        XCTAssertTrue(left.photos.contains { $0.id == sent.id })
        let gone = try XCTUnwrap(album.photos.first { photo in !left.photos.contains { $0.id == photo.id } }?.localFile)
        XCTAssertFalse(FileManager.default.fileExists(atPath: files.url(for: gone).path))
        // Своё фото удаляет iOS: изъятие уходит само.
        guard await messages.deleteForEveryone(messageID: sent.id, contactID: chat) == nil else { return XCTFail("Не удалилось") }
        let removed = try await waitForUpdate(messages, chat: chat) { rows in rows.contains { $0.alb?.removed == true } }
        XCTAssertTrue(GroupAlbums.from(removed).albums.isEmpty)
        XCTAssertFalse(removed.contains { $0.alb?.copy != nil })
        XCTAssertFalse(GroupAlbums.from(removed).pending)
        XCTAssertNil(messages.store.lastMessage(for: chat)?.alb)
        #else
        throw XCTSkip("Только на симуляторе")
        #endif
    }

    /// Получить приглашение без записи на диск и без вывода в журнал.
    private func invite(_ session: URLSession) async throws -> String {
        let endpoint = URL(string: "http://127.0.0.1:18839/f38")!
        let result: (Data, URLResponse)
        do {
            result = try await session.data(from: endpoint)
        } catch let error as URLError where error.code == .cannotConnectToHost {
            throw XCTSkip("Локальный стенд F38 не запущен")
        }
        guard (result.1 as? HTTPURLResponse)?.statusCode == 200,
              let code = String(data: result.0, encoding: .utf8)?.trimmingCharacters(in: .whitespacesAndNewlines),
              code.range(of: "^[A-Za-z0-9]{4}-?[A-Za-z0-9]{4}$", options: .regularExpression) != nil else {
            throw XCTSkip("У локального стенда F38 нет приглашения")
        }
        return code
    }

    /// Ждать очередное изменение второй стороны через обычную ленту, без внешнего канала устройства.
    private func waitForUpdate(_ messages: MessagesService, chat: String,
                               until predicate: ([ChatMessage]) -> Bool) async throws -> [ChatMessage] {
        let deadline = ContinuousClock.now.advanced(by: .seconds(60))
        repeat {
            await messages.sync()
            let rows = messages.store.messages(for: chat)
            if predicate(rows) { return rows }
            try await Task.sleep(for: .milliseconds(300))
        } while ContinuousClock.now < deadline
        throw URLError(.timedOut)
    }
}
