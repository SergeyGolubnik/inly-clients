//
// ICloudBackupStorage.swift
// Inly iOS · Services · Копия переписки
//
// Что делает: копия в `Documents/` iCloud-контейнера `iCloud.chat.inly.messenger` под NSFileCoordinator; не скачанный файл — дождаться загрузки.
// Зачем: копия без настроек пользователя (ADR-070 § «Пересмотр»).
// Связи: DirectoryBackupStorage, ChatBackup.
//

import Foundation

/// `Documents/` iCloud-контейнера приложения.
final class ICloudBackupStorage: DirectoryBackupStorage {
    /// Контейнер копии.
    static let containerID = "iCloud.chat.inly.messenger"
    /// Сколько ждать загрузки файла из iCloud.
    private static let downloadSeconds: TimeInterval = 120

    /// Хранилище в контейнере; nil — iCloud выключен или нет входа в Apple ID. Звать не на главном потоке.
    static func open() -> ICloudBackupStorage? {
        guard let container = FileManager.default.url(forUbiquityContainerIdentifier: containerID) else { return nil }
        let documents = container.appendingPathComponent("Documents", isDirectory: true)
        try? FileManager.default.createDirectory(at: documents, withIntermediateDirectories: true)
        return ICloudBackupStorage(root: documents)
    }

    /// Скопировать файл, дождавшись загрузки из iCloud.
    override func fetch(_ path: String, to local: URL) -> Bool {
        let source = root.appendingPathComponent(path)
        guard download(source) else { return false }
        var copied = false
        var error: NSError?
        NSFileCoordinator().coordinate(readingItemAt: source, options: [], error: &error) { url in
            try? FileManager.default.removeItem(at: local)
            copied = (try? FileManager.default.copyItem(at: url, to: local)) != nil
        }
        return copied && error == nil
    }

    /// Записать файл целиком под координатором (замена).
    override func put(_ path: String, from local: URL) -> Bool {
        let target = root.appendingPathComponent(path)
        try? FileManager.default.createDirectory(at: target.deletingLastPathComponent(), withIntermediateDirectories: true)
        var written = false
        var error: NSError?
        NSFileCoordinator().coordinate(writingItemAt: target, options: .forReplacing, error: &error) { url in
            let temp = FileManager.default.temporaryDirectory.appendingPathComponent("icloud-\(UUID().uuidString)")
            defer { try? FileManager.default.removeItem(at: temp) }
            guard (try? FileManager.default.copyItem(at: local, to: temp)) != nil else { return }
            if FileManager.default.fileExists(atPath: url.path) {
                written = (try? FileManager.default.replaceItemAt(url, withItemAt: temp)) != nil
            } else {
                written = (try? FileManager.default.moveItem(at: temp, to: url)) != nil
            }
        }
        return written && error == nil
    }

    /// Стереть файл под координатором.
    override func delete(_ path: String) {
        let target = root.appendingPathComponent(path)
        var error: NSError?
        NSFileCoordinator().coordinate(writingItemAt: target, options: .forDeleting, error: &error) { url in
            try? FileManager.default.removeItem(at: url)
        }
    }

    /// Файл скачан из iCloud (или был на месте); false — его нет или не дождались.
    private func download(_ url: URL) -> Bool {
        let placeholder = url.deletingLastPathComponent().appendingPathComponent(".\(url.lastPathComponent).icloud")
        let exists = FileManager.default.fileExists(atPath: url.path)
        guard exists || FileManager.default.fileExists(atPath: placeholder.path) else { return false }
        if isCurrent(url) { return true }
        try? FileManager.default.startDownloadingUbiquitousItem(at: url)
        let deadline = Date().addingTimeInterval(Self.downloadSeconds)
        while Date() < deadline {
            if isCurrent(url) { return true }
            Thread.sleep(forTimeInterval: 0.5)
        }
        return false
    }

    /// Файл на месте и актуален (не заглушка iCloud).
    private func isCurrent(_ url: URL) -> Bool {
        guard FileManager.default.fileExists(atPath: url.path) else { return false }
        let status = (try? url.resourceValues(forKeys: [.ubiquitousItemDownloadingStatusKey]))?.ubiquitousItemDownloadingStatus
        return status == nil || status == .current
    }
}
