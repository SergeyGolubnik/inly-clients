//
// DirectoryBackupStorage.swift
// Inly iOS · Services · Копия переписки
//
// Что делает: место копии в обычной папке (тесты) и основа iCloud-хранилища: файлы целиком, замена после удачной записи.
// Зачем: одна логика путей для тестов и iCloud.
// Связи: BackupStorage, ICloudBackupStorage.
//

import Foundation

/// Папка копии: тесты и основа iCloud.
class DirectoryBackupStorage: BackupStorage {
    /// Корень.
    let root: URL

    /// Папка `root`.
    init(root: URL) {
        self.root = root
    }

    /// Копия файла `path` в `local`.
    func fetch(_ path: String, to local: URL) -> Bool {
        let source = root.appendingPathComponent(path)
        guard FileManager.default.fileExists(atPath: source.path) else { return false }
        try? FileManager.default.removeItem(at: local)
        return (try? FileManager.default.copyItem(at: source, to: local)) != nil
    }

    /// Запись `path` из `local`: временный файл и замена.
    func put(_ path: String, from local: URL) -> Bool {
        let target = root.appendingPathComponent(path)
        try? FileManager.default.createDirectory(at: target.deletingLastPathComponent(), withIntermediateDirectories: true)
        let temp = target.deletingLastPathComponent().appendingPathComponent(".\(target.lastPathComponent).tmp")
        try? FileManager.default.removeItem(at: temp)
        guard (try? FileManager.default.copyItem(at: local, to: temp)) != nil else { return false }
        if FileManager.default.fileExists(atPath: target.path) {
            return (try? FileManager.default.replaceItemAt(target, withItemAt: temp)) != nil
        }
        return (try? FileManager.default.moveItem(at: temp, to: target)) != nil
    }

    /// Имена вложений.
    func mediaNames() -> Set<String> {
        Set(names(in: root.appendingPathComponent(BackupMedia.dir)))
    }

    /// Имена копий.
    func backups() -> [String] {
        names(in: root).filter { $0.hasSuffix(BackupService.fileExtension) }
    }

    /// Стереть файл.
    func delete(_ path: String) {
        try? FileManager.default.removeItem(at: root.appendingPathComponent(path))
    }

    /// Имена файлов папки; iCloud-заглушки `.<имя>.icloud` — по настоящему имени.
    func names(in dir: URL) -> [String] {
        let items = (try? FileManager.default.contentsOfDirectory(atPath: dir.path)) ?? []
        return items.compactMap { item -> String? in
            if item.hasPrefix("."), item.hasSuffix(".icloud") { return String(item.dropFirst().dropLast(".icloud".count)) }
            if item.hasPrefix(".") { return nil }
            var isDir: ObjCBool = false
            FileManager.default.fileExists(atPath: dir.appendingPathComponent(item).path, isDirectory: &isDir)
            return isDir.boolValue ? nil : item
        }
    }
}
