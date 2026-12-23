//
//  LiveShare.swift
//  Inly · Геопозиция
//
//  Что делает: журнал трансляций этого iPhone (C-0118): что идёт и кому осталось сообщить о конце. Координат в нём нет.
//  Зачем: после перезапуска приложение помнит трансляцию и обязательно сообщает собеседникам, что она кончилась.
//  Связи: LiveLocationController, ADR-105.
//

import Foundation

/// Трансляция, начатая на этом телефоне.
struct LiveShare: Codable, Equatable, Identifiable {
    /// Ключ идемпотентности сообщения: по нему находится строка истории.
    let clientID: String
    /// Чат.
    let contactID: String
    /// Запасной текст без координат.
    let text: String
    /// Срок, секунды.
    let seconds: Int
    /// Когда кончится.
    let until: Date
    /// Id на сервере; nil — начало ещё не принято.
    var messageID: String?
    /// Состав группы при начале; nil — личный чат или начало не принято.
    var members: Set<String>?
    /// Остановлена, собеседникам осталось сообщить о конце.
    var stopped = false

    /// Для списков.
    var id: String { clientID }
}

/// Журнал трансляций на диске; `url` nil — только в памяти (тесты, превью).
@MainActor
struct LiveJournal {
    /// Файл журнала.
    let url: URL?

    /// Файл рядом с историей сообщений.
    static func defaultURL() -> URL? {
        MessagesStore.defaultFileURL()?.deletingLastPathComponent().appendingPathComponent("live_locations.json")
    }

    /// Записанные трансляции.
    func read() -> [LiveShare] {
        guard let url, let data = try? Data(contentsOf: url) else { return [] }
        return (try? JSONDecoder().decode([LiveShare].self, from: data)) ?? []
    }

    /// Заменить записанное; пустой журнал — без файла.
    func write(_ shares: [LiveShare]) {
        guard let url else { return }
        do {
            guard !shares.isEmpty else {
                if FileManager.default.fileExists(atPath: url.path) { try FileManager.default.removeItem(at: url) }
                return
            }
            try FileManager.default.createDirectory(at: url.deletingLastPathComponent(), withIntermediateDirectories: true)
            // Фоновая передача идёт и с заблокированным экраном: файл доступен после первой разблокировки.
            try JSONEncoder().encode(shares).write(to: url, options: [.atomic, .completeFileProtectionUntilFirstUserAuthentication])
        } catch {
            AppLog.shared.note(.error, "геопозиция: журнал не записан (\((error as NSError).code))")
        }
    }
}
