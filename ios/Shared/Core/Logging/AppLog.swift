//
//  AppLog.swift
//  Inly · Ядро: журнал (iPhone и часы)
//
//  Что делает: один журнал на всё приложение — SDK очков, разговор, камера, ошибки. Строки идут в
//  Documents/journal.log и в консоль Xcode под идентификатором пакета; строки ошибок (с контекстом) — на сервер через
//  `LogReporter`. Подряд идущие повторы схлопываются в одну строку со счётчиком, но доходят до отчёта (ERR-0034).
//  Зачем: разбор проблем на телефоне владельца и у пользователей без панели журнала (убрана 19.09). Журнал —
//  по-русски и не локализуется; пишутся только события — никогда звук, снимки и расшифровки.
//  Связи: LogReporter, все сервисы и модели (`AppLog.shared.note`, `AppLog.trace`); тесты AppLogTests.
//

import Foundation
import os

/// Журнал приложения (единственный разрешённый синглтон, ADR-0009).
@MainActor
final class AppLog {
    /// Раздел строки журнала (значение — метка в строке, по-русски).
    enum Category: String {
        /// Очки Meta.
        case glasses = "очки"
        /// Разговор и перевод.
        case talk = "разговор"
        /// Камера.
        case camera = "камера"
        /// Ошибка (уходит на сервер).
        case error = "ошибка"
        /// Диагностика и аналитика.
        case telemetry = "диагностика"
        /// Звук и маршруты.
        case audio = "аудио"
    }

    /// Строка журнала.
    struct Entry: Identifiable, Equatable {
        /// Идентификатор строки (повторы сохраняют его).
        let id = UUID()
        /// Время первой записи.
        let time: Date
        /// Раздел.
        let category: Category
        /// Текст.
        let text: String
        /// Сколько раз подряд строка повторилась (1 — без повторов).
        var repeats = 1
    }

    /// Общий журнал: файл в Documents и отчёт на сервер.
    static let shared = AppLog(fileURL: AppLog.fileURL, reporter: .shared)
    /// Сколько последних строк остаётся в файле при обрезке.
    static let limit = 200
    /// Размер файла журнала, после которого он обрезается до `limit` строк (байт).
    private static let trimThresholdBytes = 1_000_000
    /// Логгер консоли Xcode.
    nonisolated static let logger = Logger(subsystem: Bundle.main.bundleIdentifier ?? "chat.inly.messenger", category: "App")

    /// Последняя строка — для схлопывания подряд идущих повторов (панели журнала больше нет, ленту строк не храним).
    private var last: Entry?
    /// Файл журнала этого экземпляра (`nil` — только консоль; так в тестах).
    private let fileURL: URL?
    /// Куда уходят строки ошибок (сервер).
    private let reporter: LogReporter

    /// Файл журнала в контейнере приложения (Documents/journal.log): переживает перезапуски, со сборки разработчика
    /// забирается `xcrun devicectl device copy from … --domain-type appDataContainer`. Больше 1 МБ — обрезается до
    /// последних `limit` строк. Пишутся только события — никогда звук, снимки и расшифровки.
    nonisolated static let fileURL: URL? = {
        guard let documents = FileManager.default.urls(for: .documentDirectory, in: .userDomainMask).first else { return nil }
        return documents.appendingPathComponent("journal.log")
    }()
    /// Формат времени строки файла.
    private let lineTime: DateFormatter = {
        let formatter = DateFormatter()
        formatter.dateFormat = "HH:mm:ss.SSS"
        return formatter
    }()

    /// Журнал с файлом `fileURL` и отчётом `reporter`; боевой — `shared`, тесты создают свой без файла.
    init(fileURL: URL?, reporter: LogReporter) {
        self.fileURL = fileURL
        self.reporter = reporter
        if let url = fileURL,
           let size = (try? FileManager.default.attributesOfItem(atPath: url.path)[.size] as? NSNumber)?.intValue,
           size > AppLog.trimThresholdBytes,
           let text = try? String(contentsOf: url, encoding: .utf8) {
            // Последние `limit` строк файла.
            let tail = text.split(separator: "\n", omittingEmptySubsequences: false).suffix(AppLog.limit).joined(separator: "\n")
            try? (tail + "\n").write(to: url, atomically: true, encoding: .utf8)
        }
        appendToFile("---- запуск \(Bundle.main.infoDictionary?["CFBundleShortVersionString"] ?? "?") (\(Bundle.main.infoDictionary?["CFBundleVersion"] ?? "?"))")
    }

    /// Записывает строку `text` в раздел `category` (главный актор; из фоновых потоков — `trace`).
    func note(_ category: Category, _ text: String) {
        if var repeated = last, repeated.category == category, repeated.text == text {
            repeated.repeats += 1
            last = repeated
            // Повтор не пишется заново в файл и консоль, но доходит до отчёта: серия одинаковых ошибок уходит на сервер
            // одной строкой «×N» (раньше повторы выходили до LogReporter и терялись, ERR-0034).
            reporter.observe(repeated)
            return
        }
        AppLog.logger.notice("[\(category.rawValue, privacy: .public)] \(text, privacy: .public)")
        // Новая строка журнала.
        let entry = Entry(time: Date(), category: category, text: text)
        last = entry
        appendToFile("[\(category.rawValue)] \(text)")
        // Ошибки (с несколькими строками контекста) уходят на сервер — панели журнала больше нет (владелец, 19.09).
        reporter.observe(entry)
    }

    /// Дописывает строку со временем в файл журнала (и в консоль в DEBUG).
    private func appendToFile(_ text: String) {
        // Строка файла со временем.
        let line = "\(lineTime.string(from: Date())) \(text)\n"
        #if DEBUG
        // DEBUG-сборки ещё и печатают: `xcrun devicectl device process launch --console` показывает журнал вживую.
        print(line, terminator: "")
        #endif
        guard let url = fileURL, let data = line.data(using: .utf8) else { return }
        if let handle = try? FileHandle(forWritingTo: url) {
            defer { try? handle.close() }
            _ = try? handle.seekToEnd()
            try? handle.write(contentsOf: data)
        } else {
            try? data.write(to: url)
        }
    }

    /// Потокобезопасный вход для колбэков SDK и фоновых задач.
    nonisolated static func trace(_ category: Category, _ text: String) {
        Task { @MainActor in AppLog.shared.note(category, text) }
    }

    /// Содержимое пользователя (аргументы инструментов, текст заметки) пишется в журнал только в DEBUG; Release пишет
    /// длину — расшифровки не попадают ни в консоль, ни в журнал.
    nonisolated static func userContent(_ text: String) -> String {
        #if DEBUG
        return text
        #else
        return "[\(text.count) симв.]" // журнал
        #endif
    }
}
