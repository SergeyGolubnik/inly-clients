//
//  SQLiteHistoryStorage.swift
//  Inly · Сервисы / Сообщения
//
//  Что делает: хранит историю чатов в SQLite (GRDB): при первом открытии переносит прежний `history.json` в базу
//  одной транзакцией, читает снимок по чатам и сохраняет только изменившиеся чаты одной транзакцией.
//  Зачем: ADR-046 — файл истории переписывался целиком на каждую запись, а один битый JSON откладывал всю историю;
//  построчное хранение пишет только изменённое, а переезд не теряет ни одного сообщения и повторяется после обрыва
//  (ERR-0034: дифф снимков — по значению, без списков id произвольной длины в запросах).
//  Связи: реализует HistoryStorage; пользуется MessagesStore; снимок — MessagesArchive, сообщение — ChatMessage;
//  таблицы `messages` и `history_meta` (миграция `v1`).
//

import Foundation
import GRDB

/// История чатов в SQLite с переездом из прежнего JSON.
@MainActor
final class SQLiteHistoryStorage: HistoryStorage {
    /// Открытая база истории.
    private let dbQueue: DatabaseQueue
    /// Прежний файл истории: читается один раз при переезде, потом переименовывается.
    private let legacyJSON: URL
    /// Часы для имён переименованных файлов (`history-migrated-*`, `history-unreadable-*`), секунды Unix.
    private let now: () -> Date
    /// Журнал.
    private let log = AppLog.shared
    /// Снимок, сохранённый последним: с ним по значению сравниваются чаты при записи.
    private var saved: MessagesArchive?
    /// Тест обрыва посреди переезда: бросает — транзакция откатывается, прежний JSON остаётся на месте.
    var beforeImportCommit: (() throws -> Void)?

    /// Имя базы рядом с прежним JSON.
    private static let databaseName = "history.sqlite"
    /// Пометка «прежний JSON уже перенесён».
    private static let keyImported = "json_imported"
    /// Пометка «курсор ленты сервера».
    private static let keyCursor = "cursor"
    /// Пометка «черновики по контактам».
    private static let keyDrafts = "drafts"
    /// Пометка «Переводить входящие» по контактам.
    private static let keyTranslateIncoming = "translate_incoming"
    /// Значение пометки переезда.
    private static let flagImported = "1"

    /// Открывает (или создаёт) базу `history.sqlite` в папке прежнего файла `legacyJSON`.
    /// - Parameters:
    ///   - legacyJSON: прежний файл истории; его отсутствие — истории ещё не было.
    ///   - now: часы для имени переименованного файла.
    init(legacyJSON: URL, now: @escaping () -> Date = Date.init) throws {
        self.legacyJSON = legacyJSON
        self.now = now
        // Папка истории: создаётся здесь же, как раньше при первой записи файла.
        let folder = legacyJSON.deletingLastPathComponent()
        try FileManager.default.createDirectory(at: folder, withIntermediateDirectories: true)
        // База рядом с прежним файлом: путь `fileURL` из `MessagesStore` остаётся точкой входа.
        let databaseURL = folder.appendingPathComponent(Self.databaseName)
        let queue = try DatabaseQueue(path: databaseURL.path)
        // Схема `v1` (ADR-046): сообщение — JSON одного `ChatMessage` в `payload`, поля не раскладываются.
        var migrator = DatabaseMigrator()
        migrator.registerMigration("v1") { db in
            try db.create(table: "messages") { table in
                table.column("contact_id", .text).notNull()
                table.column("id", .text).notNull()
                table.column("created_at", .double).notNull()
                table.column("payload", .blob).notNull()
                table.primaryKey(["contact_id", "id"])
            }
            try db.create(index: "messages_by_created", on: "messages", columns: ["contact_id", "created_at"])
            try db.create(table: "history_meta") { table in
                table.column("key", .text).primaryKey()
                table.column("value", .text).notNull()
            }
        }
        try migrator.migrate(queue)
        dbQueue = queue
        // История — личное: файл базы читается только после первой разблокировки телефона.
        try? FileManager.default.setAttributes([.protectionKey: FileProtectionType.completeUntilFirstUserAuthentication],
                                               ofItemAtPath: databaseURL.path)
    }

    // MARK: - Чтение

    /// Переезд прежнего JSON (один раз) и снимок из базы; nil — переезд не прошёл или база не прочиталась.
    func load() -> MessagesArchive? {
        do {
            try migrateIfNeeded()
        } catch {
            log.note(.error, "сообщения: переезд истории не прошёл — \(error.localizedDescription)")
            return nil
        }
        let archive: MessagesArchive
        do {
            archive = try snapshot()
        } catch {
            log.note(.error, "сообщения: история из базы не прочиталась — \(error.localizedDescription)")
            return nil
        }
        saved = archive
        return archive
    }

    /// Переезд прежнего JSON в базу; уже перенесённый (флаг стоит) не читается второй раз.
    private func migrateIfNeeded() throws {
        // Флаг переезда: стоит — прежний файл больше не читается.
        if try metaValue(Self.keyImported) != nil { return }
        // Прежнего файла нет — переносить нечего; флаг ставится, чтобы не искать его каждый запуск.
        guard FileManager.default.fileExists(atPath: legacyJSON.path) else {
            try putMeta(Self.keyImported, Self.flagImported)
            return
        }
        // Прежняя история; не разобралась — файл откладывается рядом, а не затирается пустой историей.
        guard let archive = parse() else {
            setAside()
            try putMeta(Self.keyImported, Self.flagImported)
            return
        }
        // Сбой транзакции — флаг не ставится, JSON не трогается: переезд повторится на следующем запуске.
        try importArchive(archive)
        markMigrated()
    }

    /// Прежняя история из файла; nil — файл не разобрался.
    private func parse() -> MessagesArchive? {
        do {
            return try JSONDecoder().decode(MessagesArchive.self, from: Data(contentsOf: legacyJSON))
        } catch {
            log.note(.error, "сообщения: файл истории не прочитался — \(error.localizedDescription)")
            return nil
        }
    }

    /// Переносит всю прежнюю историю одной транзакцией: сообщения, курсор, черновики, «Переводить входящие», флаг.
    private func importArchive(_ archive: MessagesArchive) throws {
        // Строки и пометки готовятся заранее: в транзакции — только запись.
        var chats: [(contactID: String, rows: [MessageRow])] = []
        for (contactID, messages) in archive.chats {
            chats.append((contactID, try Self.rows(of: messages, contactID: contactID)))
        }
        let cursor = String(archive.cursor)
        let drafts = try Self.encodeMeta(archive.drafts)
        let translateIncoming = try Self.encodeMeta(archive.translateIncoming)
        // Хук теста: бросает — транзакция откатывается целиком.
        let hook = beforeImportCommit
        try dbQueue.write { db in
            for chat in chats { try Self.insert(chat.rows, into: db) }
            try Self.putMeta(Self.keyCursor, cursor, into: db)
            try Self.putMeta(Self.keyDrafts, drafts, into: db)
            try Self.putMeta(Self.keyTranslateIncoming, translateIncoming, into: db)
            try Self.putMeta(Self.keyImported, Self.flagImported, into: db)
            try hook?()
        }
    }

    /// Переименовывает перенесённый файл рядом: копия остаётся на один релиз.
    private func markMigrated() {
        let name = "history-migrated-\(Int(now().timeIntervalSince1970)).json"
        move(to: name, note: "перенесённый файл истории остался рядом")
    }

    /// Откладывает нечитаемый файл рядом, чтобы первая же запись пустой истории его не затёрла (владелец 19.10).
    private func setAside() {
        let name = "history-unreadable-\(Int(now().timeIntervalSince1970)).json"
        move(to: name, note: "нечитаемый файл истории сохранён рядом")
    }

    /// Переносит прежний файл под именем `name` в той же папке.
    private func move(to name: String, note: String) {
        let target = legacyJSON.deletingLastPathComponent().appendingPathComponent(name)
        do {
            try FileManager.default.moveItem(at: legacyJSON, to: target)
            log.note(.error, "сообщения: \(note) (\(name))")
        } catch {
            log.note(.error, "сообщения: прежний файл истории не переименован — \(error.localizedDescription)")
        }
    }

    /// Снимок истории из базы: сообщения каждого чата старыми первыми, курсор, черновики, «Переводить входящие».
    private func snapshot() throws -> MessagesArchive {
        // Все сообщения: порядок запроса — порядок в чате (`rowid` разводит сообщения одной секунды).
        let rows = try dbQueue.read { db in
            try Row.fetchAll(db, sql: "SELECT contact_id, payload FROM messages ORDER BY contact_id, created_at, rowid")
        }
        var archive = MessagesArchive()
        for row in rows {
            let contactID: String = row["contact_id"]
            let payload: Data = row["payload"]
            let message = try JSONDecoder().decode(ChatMessage.self, from: payload)
            archive.chats[contactID, default: []].append(message)
        }
        archive.cursor = try metaValue(Self.keyCursor).flatMap { Int($0) } ?? 0
        archive.drafts = try Self.decode([String: String].self, from: metaValue(Self.keyDrafts)) ?? [:]
        archive.translateIncoming = try Self.decode([String: Bool].self, from: metaValue(Self.keyTranslateIncoming)) ?? [:]
        return archive
    }

    // MARK: - Запись

    /// Сохраняет снимок одной транзакцией: пишутся только чаты с другим списком (сравнение по значению), из чата
    /// уходят пропавшие строки, пропавшие чаты удаляются целиком, пометки — всегда. Сбой базы не роняет приложение:
    /// на диске остаётся прежний снимок, а следующая запись повторит эти чаты.
    func save(_ archive: MessagesArchive) throws {
        // Прежний снимок: nil — сохранений ещё не было (пишется всё).
        let previous = saved
        // Изменившиеся чаты: `MessagesStore` собирает списки заново, поэтому сравнение — по значению (ERR-0034).
        var changed: [(contactID: String, rows: [MessageRow])] = []
        for (contactID, messages) in archive.chats where previous?.chats[contactID] != messages {
            changed.append((contactID, try Self.rows(of: messages, contactID: contactID)))
        }
        // Чаты, которых в новом снимке не осталось.
        let gone = (previous.map { Set($0.chats.keys) } ?? []).subtracting(archive.chats.keys)
        let cursor = String(archive.cursor)
        let drafts = try Self.encodeMeta(archive.drafts)
        let translateIncoming = try Self.encodeMeta(archive.translateIncoming)
        try dbQueue.write { db in
            for chat in changed {
                // Чат переписывается целиком: без списка id в запросе (лимит 999 переменных SQLite).
                try db.execute(sql: "DELETE FROM messages WHERE contact_id = ?", arguments: [chat.contactID])
                try Self.insert(chat.rows, into: db)
            }
            for contactID in gone {
                try db.execute(sql: "DELETE FROM messages WHERE contact_id = ?", arguments: [contactID])
            }
            try Self.putMeta(Self.keyCursor, cursor, into: db)
            try Self.putMeta(Self.keyDrafts, drafts, into: db)
            try Self.putMeta(Self.keyTranslateIncoming, translateIncoming, into: db)
        }
        saved = archive
    }

    // MARK: - Внутреннее

    /// Строки базы для сообщений чата: `payload` — JSON одного `ChatMessage` (новые поля не требуют миграций).
    private static func rows(of messages: [ChatMessage], contactID: String) throws -> [MessageRow] {
        var rows: [MessageRow] = []
        rows.reserveCapacity(messages.count)
        for message in messages {
            rows.append(MessageRow(contactID: contactID, id: message.id,
                                   createdAt: message.createdAt.timeIntervalSince1970,
                                   payload: try encode(message)))
        }
        return rows
    }

    /// Строка таблицы `messages`.
    private struct MessageRow {
        /// Контакт (строка контакта на сервере).
        let contactID: String
        /// Id сообщения.
        let id: String
        /// Когда создано, секунды Unix.
        let createdAt: Double
        /// JSON одного сообщения.
        let payload: Data
    }

    /// Вставляет строки чата (повтор по ключу заменяется: сообщение с тем же id — то же сообщение).
    private static func insert(_ rows: [MessageRow], into db: Database) throws {
        for row in rows {
            try db.execute(sql: """
                INSERT OR REPLACE INTO messages (contact_id, id, created_at, payload) VALUES (?, ?, ?, ?)
                """, arguments: [row.contactID, row.id, row.createdAt, row.payload])
        }
    }

    /// Пишет или заменяет пометку `key`.
    private static func putMeta(_ key: String, _ value: String, into db: Database) throws {
        try db.execute(sql: "INSERT OR REPLACE INTO history_meta (key, value) VALUES (?, ?)", arguments: [key, value])
    }

    /// Значение пометки `key`; nil — пометки нет.
    private func metaValue(_ key: String) throws -> String? {
        try dbQueue.read { db in
            try String.fetchOne(db, sql: "SELECT value FROM history_meta WHERE key = ?", arguments: [key])
        }
    }

    /// Пишет пометку вне транзакции переезда (нет файла, битый файл).
    private func putMeta(_ key: String, _ value: String) throws {
        try dbQueue.write { db in try Self.putMeta(key, value, into: db) }
    }

    /// JSON значения (черновики, «Переводить входящие») — кодировщик по умолчанию, как у прежнего файла.
    private static func encode<T: Encodable>(_ value: T) throws -> Data {
        try JSONEncoder().encode(value)
    }

    /// JSON значения пометки строкой (черновики, «Переводить входящие»).
    private static func encodeMeta<T: Encodable>(_ value: T) throws -> String {
        String(decoding: try encode(value), as: UTF8.self)
    }

    /// Значение из JSON пометки; nil — пометки нет.
    private static func decode<T: Decodable>(_ type: T.Type, from value: String?) throws -> T? {
        guard let value else { return nil }
        return try JSONDecoder().decode(type, from: Data(value.utf8))
    }
}
