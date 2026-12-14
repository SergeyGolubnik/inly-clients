//
//  ChannelPostStore.swift
//  Inly · Каналы
//
//  Что делает: посты каналов на устройстве — как пришли с сервера (тело зашифровано), курсор `seq` и «прочитано до num»;
//  файл на канал в Application Support/channels.
//  Зачем: лента по курсору без повторной загрузки; открытый текст на диск не пишется — расшифровка при показе, и пост,
//  ждавший ключ, открывается сам, когда ключ пришёл.
//  Связи: ChannelService; как ChannelPostStore.kt на Android.
//

import Foundation

/// Лента канала на устройстве.
struct ChannelLog: Codable, Equatable {
    var seq = 0
    var read = 0
    var posts: [ChannelPostDTO] = []
}

/// Ленты каналов.
@MainActor
final class ChannelPostStore {
    private let directory: URL?
    private(set) var logs: [String: ChannelLog] = [:]
    /// Лента изменилась (сервис перерисовывает).
    var onChange: (() -> Void)?

    init(directory: URL?) { self.directory = directory }

    static func defaultDirectory() -> URL? {
        FileManager.default.urls(for: .applicationSupportDirectory, in: .userDomainMask).first?.appendingPathComponent("channels")
    }

    /// Лента канала (с диска при первом обращении).
    func log(_ groupID: String) -> ChannelLog {
        if let known = logs[groupID] { return known }
        var log = ChannelLog()
        if let url = file(groupID), let data = try? Data(contentsOf: url), let saved = try? JSONDecoder().decode(ChannelLog.self, from: data) {
            log = saved
        }
        logs[groupID] = log
        return log
    }

    /// Новые и изменённые посты в ленту; курсор — не меньше `seq`.
    func merge(_ groupID: String, _ posts: [ChannelPostDTO], seq: Int) {
        var log = log(groupID)
        var byID = Dictionary(uniqueKeysWithValues: log.posts.map { ($0.id, $0) })
        for p in posts where byID[p.id].map({ p.seq >= $0.seq }) ?? true { byID[p.id] = p }
        log.posts = byID.values.sorted { $0.num < $1.num }
        log.seq = max(log.seq, seq, posts.map(\.seq).max() ?? 0)
        save(groupID, log)
    }

    /// Прочитано до `num` (только вверх); true — сдвинулось.
    func markRead(_ groupID: String, _ num: Int) -> Bool {
        var log = log(groupID)
        guard num > log.read else { return false }
        log.read = num
        save(groupID, log)
        return true
    }

    private func save(_ groupID: String, _ log: ChannelLog) {
        logs[groupID] = log
        onChange?()
        guard let url = file(groupID), let data = try? JSONEncoder().encode(log) else { return }
        try? FileManager.default.createDirectory(at: url.deletingLastPathComponent(), withIntermediateDirectories: true)
        try? data.write(to: url, options: [.atomic, .completeFileProtectionUntilFirstUserAuthentication])
    }

    private func file(_ groupID: String) -> URL? { directory?.appendingPathComponent("\(groupID).json") }
}
