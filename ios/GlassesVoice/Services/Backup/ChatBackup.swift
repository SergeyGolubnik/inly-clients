//
// ChatBackup.swift
// Inly iOS · Services · Копия переписки
//
// Что делает: копия переписки на iPhone (C-0065, ADR-070 § «Пересмотр»): iCloud-контейнер приложения, **включена по
// умолчанию** (флажок выключает); раз в сутки при уходе в фон (фоновая задача), «Создать сейчас», возврат переписки после
// восстановления по фразе, новая обёртка после новой фразы; после переноса на новый телефон копия больше не пишется.
// Состояние — для экрана Настройки → «Копия переписки» (Ф4b).
// Зачем: экраны работают с готовым состоянием и командами.
// Связи: BackupService, ICloudBackupStorage, BackupKeyStore, StorageKeys.Defaults; пара на Kotlin — AndroidBackup.kt.
//

import Foundation
import Observation
import UIKit

/// Копия переписки для экранов.
@MainActor
@Observable
final class ChatBackup {
    /// Флажок «Копия переписки».
    private(set) var enabled: Bool
    /// Время последней удачной копии; nil — не было.
    private(set) var lastAt: Date?
    /// Что кладём.
    private(set) var options: BackupOptions
    /// Копия или восстановление идёт.
    private(set) var running = false
    /// Последняя копия не записалась.
    private(set) var problem: BackupOutcome?
    /// Итог возврата переписки после восстановления; nil — не было.
    private(set) var restored: RestoreOutcome?

    /// Сервис копии.
    @ObservationIgnored private let service: BackupService
    /// Ключ копии и обёртка.
    @ObservationIgnored private let keys: BackupKeyStore
    /// Настройки копии.
    @ObservationIgnored private let defaults: UserDefaults
    /// Место копии.
    @ObservationIgnored private let storage: () async -> BackupStorage?

    /// Копия на `defaults`; `storage` — место копии (по умолчанию iCloud-контейнер, открывается не на главном потоке).
    init(service: BackupService, keys: BackupKeyStore, defaults: UserDefaults = .standard,
         storage: @escaping () async -> BackupStorage? = { await Task.detached { ICloudBackupStorage.open() }.value }) {
        self.service = service
        self.keys = keys
        self.defaults = defaults
        self.storage = storage
        enabled = !defaults.bool(forKey: StorageKeys.Defaults.backupOff)
        let last = defaults.double(forKey: StorageKeys.Defaults.backupLastAt)
        lastAt = last > 0 ? Date(timeIntervalSince1970: last) : nil
        options = BackupOptions(media: defaults.bool(forKey: StorageKeys.Defaults.backupMedia),
                                video: defaults.bool(forKey: StorageKeys.Defaults.backupVideo))
    }

    /// Флажок. Выключение не стирает копию в iCloud (её стирают в Настройках iPhone → Apple ID → iCloud).
    func setEnabled(_ value: Bool) {
        enabled = value
        defaults.set(!value, forKey: StorageKeys.Defaults.backupOff)
        problem = nil
    }

    /// Вложения и видео.
    func setOptions(_ value: BackupOptions) {
        options = value
        defaults.set(value.media, forKey: StorageKeys.Defaults.backupMedia)
        defaults.set(value.video, forKey: StorageKeys.Defaults.backupVideo)
    }

    /// Приложение ушло в фон: копия, если включена, фраза есть и прошлой больше суток.
    func onBackground() {
        let due = lastAt.map { Date().timeIntervalSince($0) > 86_400 } ?? true
        guard enabled, due, !keys.wraps().isEmpty, !running else { return }
        // Фоновая задача: iOS даёт дописать копию после сворачивания.
        var task = UIBackgroundTaskIdentifier.invalid
        task = UIApplication.shared.beginBackgroundTask(withName: "inly.backup") {
            UIApplication.shared.endBackgroundTask(task)
            task = .invalid
        }
        Task {
            _ = await backupNow()
            if task != .invalid { UIApplication.shared.endBackgroundTask(task) }
        }
    }

    /// «Создать сейчас».
    @discardableResult
    func backupNow() async -> BackupOutcome {
        running = true
        defer { running = false }
        let outcome: BackupOutcome
        // Без фразы копию нечем открыть — это важнее, чем выключенный iCloud.
        if keys.wraps().isEmpty {
            outcome = .noPhrase
        } else if let place = await storage() {
            outcome = await service.backup(place, options: options)
        } else {
            outcome = .noAccess
        }
        if case .saved(let createdAt, _) = outcome {
            lastAt = Date(timeIntervalSince1970: TimeInterval(createdAt))
            defaults.set(TimeInterval(createdAt), forKey: StorageKeys.Defaults.backupLastAt)
            problem = nil
        } else {
            problem = outcome
        }
        return outcome
    }

    /// После восстановления по фразе (ключ фразы в памяти): вернуть переписку из iCloud.
    @discardableResult
    func restore() async -> RestoreOutcome {
        running = true
        defer { running = false }
        let outcome: RestoreOutcome
        if let place = await storage() {
            outcome = await service.restore(place)
        } else {
            outcome = .noAccess
        }
        AppLog.trace(.talk, "копия: восстановление — \(outcome)")
        restored = outcome
        return outcome
    }

    /// Новая фраза записана: копия получает новую обёртку ключа (тело не перекачивается).
    func onPhraseChanged() async {
        guard enabled, let place = await storage() else { return }
        _ = await service.rewrap(place)
    }

    /// Учётная запись ушла на новый телефон (тот же device_id): эта копия больше не пишется.
    func stopAfterTransfer() {
        keys.dropPhraseWrap()
    }
}
