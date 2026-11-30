//
//  LogReporter.swift
//  Inly · Ядро: журнал (iPhone и часы)
//
//  Что делает: отправляет строки ошибок журнала на сервер Inly (владелец, 19.09: карточки журнала в приложении
//  больше нет). Каждая строка `.error` ставится в очередь с тремя предыдущими строками контекста и уходит одной пачкой
//  через десять секунд по токену устройства (`POST /v1/log`) — с версией, сборкой, вариантом, ОС и моделью устройства,
//  никогда с именем устройства, звуком, снимками и расшифровками (Release и так скрывает содержимое пользователя).
//  Серия повторов одной ошибки — одна строка «×N» (ERR-0034).
//  Зачем: ошибки пользователей видны владельцу без доступа к телефону.
//  Связи: AppLog (источник строк), BackendSessionClient.postLog; AppRootView и GlassesVoiceWatchApp (configure);
//  тесты AppLogTests.
//

import Foundation
#if canImport(WatchKit)
import WatchKit
#elseif canImport(UIKit)
import UIKit
#endif

/// Отчёт об ошибках журнала на сервер. Без клиента сервера (ключ на устройстве) ничего не отправляется; неудачная
/// отправка молча откладывается до следующей ошибки, чтобы не записать в журнал саму себя по кругу.
@MainActor
final class LogReporter {
    /// Общий отчёт (его использует `AppLog.shared`).
    static let shared = LogReporter()
    /// Сколько строк контекста уходит перед ошибкой.
    static let contextLines = 3
    /// Задержка пачки после первой ошибки (с).
    static let delaySeconds: UInt64 = 10
    /// Предел очереди строк (старые отбрасываются).
    static let queueLimit = 200

    /// Клиент сервера на момент отправки (nil — отправлять некуда).
    private var clientFactory: () -> BackendSessionClient? = { nil }
    /// Последние строки журнала — контекст для следующей ошибки.
    private var recent: [AppLog.Entry] = []
    /// Очередь строк на отправку.
    private var pending: [AppLog.Entry] = []
    /// Отложенная отправка пачки.
    private var flushTask: Task<Void, Never>?

    /// Задаёт источник клиента сервера; если очередь не пуста — планирует отправку.
    func configure(client: @escaping () -> BackendSessionClient?) {
        clientFactory = client
        if !pending.isEmpty { schedule() }
    }

    /// Вызывается `AppLog.note` для каждой строки — и для каждого повтора последней (тот же `id`, выросший `repeats`):
    /// серия одинаковых ошибок — одна строка «текст ×N» в очереди, а не потерянный сигнал (ERR-0034).
    func observe(_ entry: AppLog.Entry) {
        if let index = recent.lastIndex(where: { $0.id == entry.id }) {
            recent[index] = entry
        } else {
            recent.append(entry)
            if recent.count > LogReporter.contextLines + 1 { recent.removeFirst(recent.count - LogReporter.contextLines - 1) }
        }
        guard entry.category == .error else { return }
        if let index = pending.firstIndex(where: { $0.id == entry.id }) {
            // Повтор ещё не отправленной строки: обновить счётчик на месте — очередь не растёт.
            pending[index] = entry
        } else {
            // Новая ошибка — с контекстом; повтор уже отправленной — одной строкой (контекст ушёл с первой), счётчик
            // в ней общий с начала серии.
            if entry.repeats == 1 {
                for line in recent.dropLast() where !pending.contains(where: { $0.id == line.id }) { pending.append(line) }
            }
            pending.append(entry)
        }
        if pending.count > LogReporter.queueLimit { pending.removeFirst(pending.count - LogReporter.queueLimit) }
        schedule()
    }

    /// Очередь строк, ещё не отправленных на сервер (для тестов).
    var queued: [AppLog.Entry] { pending }

    /// Планирует отправку пачки через `delaySeconds`, если она ещё не запланирована.
    private func schedule() {
        guard flushTask == nil else { return }
        flushTask = Task { [weak self] in
            try? await Task.sleep(nanoseconds: LogReporter.delaySeconds * 1_000_000_000)
            await self?.flush()
        }
    }

    /// Отправляет очередь одной пачкой; при ошибке строки возвращаются в очередь.
    func flush() async {
        flushTask = nil
        guard !pending.isEmpty, let client = clientFactory() else { return }
        // Пачка на отправку.
        let batch = pending
        pending = []
        // Строки пачки в формате сервера; повторы — с «×N».
        let entries = batch.map { entry -> [String: Any] in
            ["at": Int(entry.time.timeIntervalSince1970), "category": entry.category.rawValue,
             "text": entry.repeats > 1 ? "\(entry.text) ×\(entry.repeats)" : entry.text]
        }
        do {
            try await client.postLog(entries: entries, app: LogReporter.appInfo)
        } catch {
            // Пачка ждёт следующей ошибки; сам сбой в журнал не пишем (он бы встал в очередь сам за собой).
            pending = batch + pending
            if pending.count > LogReporter.queueLimit { pending.removeFirst(pending.count - LogReporter.queueLimit) }
        }
    }

    /// Сведения о приложении для отчёта: версия, сборка, вариант, ОС, модель, платформа — без имени устройства.
    static let appInfo: [String: String] = {
        // Info.plist, uname и модель устройства.
        let info = Bundle.main.infoDictionary ?? [:]
        var uname = utsname()
        uname_r(&uname)
        let model = withUnsafePointer(to: &uname.machine) { pointer in
            pointer.withMemoryRebound(to: CChar.self, capacity: Int(_SYS_NAMELEN)) { String(cString: $0) }
        }
        let variant = "store"
        #if os(watchOS)
        let device = WKInterfaceDevice.current()
        let platform = "watchos", os = "\(device.systemName) \(device.systemVersion)"
        #else
        let device = UIDevice.current
        let platform = device.userInterfaceIdiom == .pad ? "ipados" : "ios", os = "\(device.systemName) \(device.systemVersion)"
        #endif
        return ["version": info["CFBundleShortVersionString"] as? String ?? "?", "build": info["CFBundleVersion"] as? String ?? "?",
                "variant": variant, "os": os, "model": model, "platform": platform]
    }()
}

/// `uname` без предупреждения о неиспользуемом результате.
private func uname_r(_ name: UnsafeMutablePointer<utsname>) { _ = uname(name) }
