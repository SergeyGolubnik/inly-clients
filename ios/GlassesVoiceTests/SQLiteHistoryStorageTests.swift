//
//  SQLiteHistoryStorageTests.swift
//  Inly · Тесты сообщений
//
//  Что делает: проверяет хранилище истории в SQLite (ADR-046) — переезд прежнего `history.json` без потерь (все поля
//  сообщения, курсор, черновики, «Переводить входящие»), повторный запуск без дублей, битый файл в сторону, обрыв
//  переезда без потери файла, старая запись с языками сообщения (до ADR-025), запись изменившихся чатов, пустой
//  снимок, порядок по времени и 1500 сообщений в чате, а также что `MessagesStore` без снимка ничего не пишет.
//  Зачем: H-0005-ios — история переехала из одного JSON в базу; ошибка переезда или записи теряет переписку навсегда
//  (ADR-0027: сервер хранит тело только до доставки).
//  Связи: SQLiteHistoryStorage, HistoryStorage, MessagesStore, MessagesArchive, ChatMessage.
//

import SQLite3
import XCTest
@testable import GlassesVoice

/// Тесты хранилища истории в SQLite.
@MainActor
final class SQLiteHistoryStorageTests: XCTestCase {
    /// Контакт первой переписки.
    private let contactA = "9a8b7c6d-5e4f-4a3b-8c2d-1e0f9a8b7c6d"
    /// Контакт второй переписки.
    private let contactB = "5f0c1d2e-3a4b-4c5d-8e6f-7a8b9c0d1e2f"
    /// Папка теста: прежний JSON, база, переименованные файлы.
    private var folder: URL!

    /// Прежний файл истории.
    private var historyURL: URL { folder.appendingPathComponent("history.json") }
    /// База истории.
    private var databaseURL: URL { folder.appendingPathComponent("history.sqlite") }

    /// Своя временная папка.
    override func setUp() async throws {
        folder = FileManager.default.temporaryDirectory.appendingPathComponent("sqlite-history-\(UUID().uuidString)")
        try FileManager.default.createDirectory(at: folder, withIntermediateDirectories: true)
    }

    /// Папка теста удаляется.
    override func tearDown() async throws {
        try? FileManager.default.removeItem(at: folder)
    }

    // MARK: - Переезд

    /// Прежний JSON со всеми полями сообщения переносится без потерь, а сам файл переименовывается.
    func testMigrationKeepsEverything() throws {
        let archive = richArchive()
        try writeJSON(archive)

        let storage = try SQLiteHistoryStorage(legacyJSON: historyURL)
        let loaded = try XCTUnwrap(storage.load())

        XCTAssertEqual(loaded, archive, "перенос совпадает с прежним файлом по значению")
        XCTAssertEqual(loaded.chats[contactA]?.count, 2)
        XCTAssertEqual(loaded.chats[contactB]?.count, 1)
        XCTAssertEqual(loaded.cursor, 42)
        XCTAssertEqual(loaded.drafts, [contactA: "черновик"])
        XCTAssertEqual(loaded.translateIncoming, [contactA: true, contactB: false])
        // Прежний файл переименован рядом и больше не читается.
        XCTAssertFalse(FileManager.default.fileExists(atPath: historyURL.path))
        XCTAssertEqual(try names(withPrefix: "history-migrated-").count, 1)
        XCTAssertTrue(FileManager.default.fileExists(atPath: databaseURL.path))
    }

    /// Второй `load()` и новый экземпляр на той же папке — без дублей; новый `history.json` не импортируется.
    func testSecondLoadDoesNotImportAgain() throws {
        let archive = richArchive()
        try writeJSON(archive)

        let storage = try SQLiteHistoryStorage(legacyJSON: historyURL)
        XCTAssertEqual(storage.load(), archive)
        XCTAssertEqual(storage.load(), archive, "повторное чтение того же экземпляра — тот же снимок")

        // Новая история в прежнем файле: переезд уже был, файл не читается.
        var other = MessagesArchive()
        other.chats[contactA] = [message("новое", contact: contactA)]
        other.cursor = 999
        try writeJSON(other)

        let reopened = try SQLiteHistoryStorage(legacyJSON: historyURL)
        let loaded = try XCTUnwrap(reopened.load())
        XCTAssertEqual(loaded, archive, "новый history.json после переезда не читается")
        XCTAssertEqual(loaded.chats[contactA]?.count, 2, "дублей нет")
        XCTAssertTrue(FileManager.default.fileExists(atPath: historyURL.path), "чужой файл не переименовывается")
    }

    /// Старая история с языками сообщения (`sourceLanguage`/`targetLanguage`, до ADR-025) читается целиком, а новые
    /// записи этих полей уже не содержат: поле перестало писаться, колонка и формат не менялись.
    func testOldMessagesWithLanguagesRead() throws {
        var archive = MessagesArchive()
        archive.chats[contactA] = [message("m1", contact: contactA, text: "Hola")]
        archive.cursor = 7
        try writeJSONWithLanguages(archive)

        let storage = try SQLiteHistoryStorage(legacyJSON: historyURL)
        let loaded = try XCTUnwrap(storage.load())
        XCTAssertEqual(loaded.chats[contactA]?.first?.text, "Hola", "старая запись с языками читается")
        XCTAssertEqual(loaded.chats[contactA]?.first?.id, "m1")
        XCTAssertEqual(loaded.cursor, 7)
        // Новые записи: поля языков больше не пишутся.
        let stored = try payload("m1")
        XCTAssertFalse(stored.contains("sourceLanguage"), "язык сообщения больше не пишется")
        XCTAssertFalse(stored.contains("targetLanguage"), "язык собеседника больше не пишется")
    }

    /// Битый прежний JSON откладывается рядом, история пустая, флаг переезда стоит.
    func testBrokenJSONIsSetAside() throws {
        let broken = Data("{not json".utf8)
        try broken.write(to: historyURL)

        let storage = try SQLiteHistoryStorage(legacyJSON: historyURL)
        let loaded = try XCTUnwrap(storage.load())
        XCTAssertEqual(loaded, MessagesArchive(), "битый файл — пустая история")
        let aside = try XCTUnwrap(try names(withPrefix: "history-unreadable-").first)
        XCTAssertEqual(try Data(contentsOf: folder.appendingPathComponent(aside)), broken, "файл сохранён байт в байт")

        // Флаг стоит: положенный рядом исправный файл больше не переносится.
        var fixed = MessagesArchive()
        fixed.chats[contactA] = [message("m1", contact: contactA)]
        try writeJSON(fixed)
        XCTAssertEqual(try SQLiteHistoryStorage(legacyJSON: historyURL).load(), MessagesArchive())
    }

    /// Прежнего файла нет — история пустая, база создана.
    func testNoLegacyJSONMeansEmptyHistory() throws {
        let storage = try SQLiteHistoryStorage(legacyJSON: historyURL)
        XCTAssertEqual(try XCTUnwrap(storage.load()), MessagesArchive())
        XCTAssertTrue(FileManager.default.fileExists(atPath: databaseURL.path))
        XCTAssertEqual(try names(withPrefix: "history-unreadable-").count, 0)
    }

    /// Обрыв посреди переезда: `load()` ничего не отдаёт, JSON на месте, база пустая — и следующий запуск переносит всё.
    func testFailedImportKeepsJSONAndRetries() throws {
        let archive = richArchive()
        try writeJSON(archive)

        let storage = try SQLiteHistoryStorage(legacyJSON: historyURL)
        storage.beforeImportCommit = { throw TestFailure.interrupted }
        XCTAssertNil(storage.load(), "переезд не прошёл — снимка нет, запись запрещена")
        XCTAssertTrue(FileManager.default.fileExists(atPath: historyURL.path), "прежний файл не тронут")
        XCTAssertEqual(try messageCount(), 0, "транзакция переезда откатилась целиком")
        XCTAssertEqual(try names(withPrefix: "history-migrated-").count, 0)

        // Следующий запуск (без хука) переносит всё.
        let retried = try SQLiteHistoryStorage(legacyJSON: historyURL)
        XCTAssertEqual(retried.load(), archive)
        XCTAssertEqual(try messageCount(), 3)
        XCTAssertFalse(FileManager.default.fileExists(atPath: historyURL.path))
    }

    // MARK: - Запись

    /// Правка, удаление сообщения, удаление чата, курсор и черновик доезжают до нового экземпляра.
    func testSaveWritesChanges() throws {
        let storage = try SQLiteHistoryStorage(legacyJSON: historyURL)
        var archive = try XCTUnwrap(storage.load())
        archive.chats[contactA] = [
            message("m1", contact: contactA, text: "Hola"),
            message("m2", contact: contactA, text: "Adiós", createdAt: 1_760_500_100),
        ]
        archive.chats[contactB] = [message("m3", contact: contactB, text: "Привет")]
        archive.cursor = 10
        archive.drafts = [contactB: "недописанное"]
        archive.translateIncoming = [contactB: true]
        try storage.save(archive)
        XCTAssertEqual(try reopened(), archive, "новый экземпляр видит записанное")

        // Правка сообщения, удаление второго, курсор и черновик — и ничего лишнего.
        var chat = try XCTUnwrap(archive.chats[contactA])
        chat[0].text = "Hola!"
        chat.remove(at: 1)
        archive.chats[contactA] = chat
        archive.cursor = 20
        archive.drafts = [contactB: "новое", contactA: "ещё"]
        try storage.save(archive)
        XCTAssertEqual(try reopened(), archive)

        // Удалённый чат уходит целиком, второй остаётся.
        archive.chats[contactB] = nil
        archive.drafts[contactB] = nil
        try storage.save(archive)
        let afterRemoval = try reopened()
        XCTAssertEqual(afterRemoval, archive)
        XCTAssertNil(afterRemoval.chats[contactB], "чат удалён")
        XCTAssertEqual(afterRemoval.chats[contactA]?.count, 1)
    }

    /// «Удалить мои данные»: пустой снимок — база пустая, курсор 0.
    func testEmptySnapshotClearsDatabase() throws {
        let storage = try SQLiteHistoryStorage(legacyJSON: historyURL)
        try storage.save(richArchive())
        XCTAssertEqual(try messageCount(), 3)
        XCTAssertEqual(try reopened().cursor, 42)

        try storage.save(MessagesArchive())
        XCTAssertEqual(try messageCount(), 0, "ни одного сообщения не осталось")
        XCTAssertEqual(try reopened(), MessagesArchive(), "история пустая, курсор 0")
    }

    // MARK: - Порядок и объём

    /// Сообщения читаются старыми первыми, даже если записаны вразнобой.
    func testMessagesAreReadInTimeOrder() throws {
        let storage = try SQLiteHistoryStorage(legacyJSON: historyURL)
        var archive = MessagesArchive()
        archive.chats[contactA] = [
            message("позднее", contact: contactA, createdAt: 1_760_500_300),
            message("раннее", contact: contactA, createdAt: 1_760_500_100),
            message("среднее", contact: contactA, createdAt: 1_760_500_200),
        ]
        try storage.save(archive)
        XCTAssertEqual(try reopened().chats[contactA]?.map(\.id), ["раннее", "среднее", "позднее"])
    }

    /// 1500 сообщений в одном чате пишутся и читаются целиком: запросы без списков id не упираются в лимит переменных.
    func testLongChatIsStoredWhole() throws {
        let storage = try SQLiteHistoryStorage(legacyJSON: historyURL)
        var archive = MessagesArchive()
        archive.chats[contactA] = (0..<1500).map { index in
            message("m\(index)", contact: contactA, text: "сообщение \(index)", createdAt: 1_760_500_000 + Double(index))
        }
        try storage.save(archive)
        XCTAssertEqual(try messageCount(), 1500)
        XCTAssertEqual(try reopened().chats[contactA]?.count, 1500)
        XCTAssertEqual(try reopened().chats[contactA]?.last?.id, "m1499")

        // Правка одного сообщения в длинном чате — чат переписывается, остальные не теряются.
        var chat = try XCTUnwrap(archive.chats[contactA])
        chat[700].text = "исправлено"
        archive.chats[contactA] = chat
        try storage.save(archive)
        XCTAssertEqual(try reopened().chats[contactA]?[700].text, "исправлено")
        XCTAssertEqual(try reopened().chats[contactA]?.count, 1500)
    }

    // MARK: - MessagesStore

    /// Хранилище без снимка: история пустая, запись не выполняется — пустой снимок не становится правдой.
    func testStoreDoesNotSaveWithoutSnapshot() {
        let storage = FailingHistoryStorage()
        let store = MessagesStore(storage: storage)
        XCTAssertTrue(store.messages(for: contactA).isEmpty)
        store.insert(message("m1", contact: contactA))
        store.setDraft("текст", for: contactA)
        store.flush()
        XCTAssertEqual(storage.saves, 0, "без снимка из хранилища запись отключена")
        XCTAssertEqual(storage.loads, 1)
    }

    /// С3 · Сбой записи в базу: приложение не падает, чат в памяти цел, ошибка — в журнал (H-0043).
    func test_С3_WriteFailureKeepsTheChatAndLogsIt() {
        let storage = ThrowingHistoryStorage()
        let store = MessagesStore(storage: storage)
        store.insert(message("m1", contact: contactA))
        store.flush()
        XCTAssertEqual(storage.saves, 1, "запись была")
        XCTAssertEqual(store.messages(for: contactA).map(\.id), ["m1"], "снимок в памяти цел — работа продолжается")
        XCTAssertTrue(LogReporter.shared.queued.contains { $0.category == .error && $0.text.contains("история не записалась") },
                      "ошибка записи попала в журнал")
    }

    // MARK: - Сборка данных

    /// Прежняя история со всеми полями `ChatMessage`: вложение, реакции, доставка, отказ, `seq`, даты.
    private func richArchive() -> MessagesArchive {
        var archive = MessagesArchive()
        archive.chats[contactA] = [
            ChatMessage(id: "m1", clientID: "c1", contactID: contactA, outgoing: false,
                        text: "Hola",
                        replyTo: "m0", forwarded: true,
                        createdAt: Date(timeIntervalSince1970: 1_760_500_000),
                        editedAt: Date(timeIntervalSince1970: 1_760_500_050), deleted: false,
                        deliveredAt: Date(timeIntervalSince1970: 1_760_500_100),
                        readAt: Date(timeIntervalSince1970: 1_760_500_200),
                        reactionMine: "👍", reactionPeer: "❤️", delivery: .sent, failureCode: nil, seq: 41,
                        attachment: ChatAttachment(kind: .image, mime: "image/jpeg", name: "фото.jpg", size: 1234,
                                                   durationMs: 5000, width: 640, height: 480, localFile: "f1.jpg",
                                                   translatedFile: "f1-tr.wav", serverID: "srv-1", available: true,
                                                   transfer: .downloading, progress: 0.5)),
            ChatMessage(id: "m2", clientID: "c2", contactID: contactA, outgoing: true,
                        text: "Привет",
                        replyTo: nil, forwarded: false,
                        createdAt: Date(timeIntervalSince1970: 1_760_500_400),
                        editedAt: nil, deleted: false, deliveredAt: nil, readAt: nil,
                        reactionMine: nil, reactionPeer: nil, delivery: .failed,
                        failureCode: "peer_blocked", seq: 43, attachment: nil),
        ]
        archive.chats[contactB] = [
            ChatMessage(id: "m3", clientID: nil, contactID: contactB, outgoing: false,
                        text: nil, replyTo: nil, forwarded: false,
                        createdAt: Date(timeIntervalSince1970: 1_760_500_500),
                        editedAt: Date(timeIntervalSince1970: 1_760_500_600), deleted: true,
                        deliveredAt: nil, readAt: Date(timeIntervalSince1970: 1_760_500_700),
                        reactionMine: "😀", reactionPeer: nil, delivery: .sent, failureCode: nil, seq: 44,
                        attachment: nil),
        ]
        archive.cursor = 42
        archive.drafts = [contactA: "черновик"]
        archive.translateIncoming = [contactA: true, contactB: false]
        return archive
    }

    /// Сообщение для тестов.
    private func message(_ id: String, contact: String, outgoing: Bool = false, text: String? = "текст",
                         createdAt: Double = 1_760_500_000) -> ChatMessage {
        ChatMessage(id: id, clientID: nil, contactID: contact, outgoing: outgoing, text: text,
                    createdAt: Date(timeIntervalSince1970: createdAt))
    }

    /// Пишет прежний файл истории.
    private func writeJSON(_ archive: MessagesArchive) throws {
        try JSONEncoder().encode(archive).write(to: historyURL)
    }

    /// Пишет прежний файл истории, добавляя каждому сообщению языки старой сборки (до ADR-025).
    private func writeJSONWithLanguages(_ archive: MessagesArchive) throws {
        let encoded = try JSONEncoder().encode(archive)
        guard var object = try JSONSerialization.jsonObject(with: encoded) as? [String: Any],
              var chats = object["chats"] as? [String: Any] else { return XCTFail("прежний файл истории не собрался") }
        for (contactID, value) in chats {
            guard var messages = value as? [[String: Any]] else { continue }
            for index in messages.indices {
                messages[index]["sourceLanguage"] = "es"
                messages[index]["targetLanguage"] = "ru"
            }
            chats[contactID] = messages
        }
        object["chats"] = chats
        try JSONSerialization.data(withJSONObject: object).write(to: historyURL)
    }

    /// Снимок из нового экземпляра хранилища на той же папке.
    private func reopened() throws -> MessagesArchive {
        try XCTUnwrap(try SQLiteHistoryStorage(legacyJSON: historyURL).load())
    }

    /// Имена файлов папки с началом `prefix`.
    private func names(withPrefix prefix: String) throws -> [String] {
        try FileManager.default.contentsOfDirectory(atPath: folder.path).filter { $0.hasPrefix(prefix) }.sorted()
    }

    /// Сколько сообщений лежит в базе (напрямую, в обход хранилища).
    private func messageCount() throws -> Int {
        var handle: OpaquePointer?
        XCTAssertEqual(sqlite3_open(databaseURL.path, &handle), SQLITE_OK)
        defer { sqlite3_close(handle) }
        var statement: OpaquePointer?
        XCTAssertEqual(sqlite3_prepare_v2(handle, "SELECT COUNT(*) FROM messages", -1, &statement, nil), SQLITE_OK)
        defer { sqlite3_finalize(statement) }
        XCTAssertEqual(sqlite3_step(statement), SQLITE_ROW)
        return Int(sqlite3_column_int(statement, 0))
    }

    /// JSON сообщения в базе (напрямую, в обход хранилища).
    private func payload(_ id: String) throws -> String {
        var handle: OpaquePointer?
        XCTAssertEqual(sqlite3_open(databaseURL.path, &handle), SQLITE_OK)
        defer { sqlite3_close(handle) }
        var statement: OpaquePointer?
        XCTAssertEqual(sqlite3_prepare_v2(handle, "SELECT payload FROM messages WHERE id = ?", -1, &statement, nil), SQLITE_OK)
        defer { sqlite3_finalize(statement) }
        // Значение копируется в SQLite (`SQLITE_TRANSIENT`): буфер Swift-строки живёт только до конца вызова.
        sqlite3_bind_text(statement, 1, id, -1, unsafeBitCast(-1, to: sqlite3_destructor_type.self))
        XCTAssertEqual(sqlite3_step(statement), SQLITE_ROW)
        return sqlite3_column_text(statement, 0).map { String(cString: $0) } ?? ""
    }
}

/// Сбой в тесте переезда.
private enum TestFailure: Error {
    /// Обрыв посреди транзакции переезда.
    case interrupted
}

/// Хранилище, которое не отдаёт снимок (переезд не прошёл): считает чтения и записи.
@MainActor
private final class FailingHistoryStorage: HistoryStorage {
    /// Сколько раз просили снимок.
    private(set) var loads = 0
    /// Сколько раз просили записать.
    private(set) var saves = 0

    /// Снимка нет — хранилище недоступно.
    func load() -> MessagesArchive? {
        loads += 1
        return nil
    }

    /// Запись считается, но никуда не идёт.
    func save(_ archive: MessagesArchive) throws {
        saves += 1
    }
}

/// Хранилище, у которого снимок читается, а запись падает (диск заполнен).
@MainActor
private final class ThrowingHistoryStorage: HistoryStorage {
    /// Сколько раз просили записать.
    private(set) var saves = 0

    /// Пустой снимок — хранилище доступно.
    func load() -> MessagesArchive? { MessagesArchive() }

    /// Запись падает.
    func save(_ archive: MessagesArchive) throws {
        saves += 1
        throw TestFailure.interrupted
    }
}
