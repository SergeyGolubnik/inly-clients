//
//  AttachmentFiles.swift
//  Inly · Сервисы / Сообщения
//
//  Что делает: папка файлов вложений на телефоне (Application Support/Attachments): записать данные или скопировать файл
//  под новым именем, путь по имени, удалить, общий размер, очистить всё.
//  Зачем: Ф9b — файл вложения хранится только здесь (сервер стирает его после доставки); «Данные и хранилище» показывает
//  размер и чистит папку.
//  Связи: MessagesStore (удаление вместе с сообщениями), MessagesService+Attachments, AttachmentPreparer,
//  SettingsStorageViewModel.
//

import Foundation

/// Файлы вложений.
final class AttachmentFiles {
    /// Папка.
    let directory: URL

    /// Файлы в папке `directory` (создаётся при первой записи).
    init(directory: URL) {
        self.directory = directory
    }

    /// Папка по умолчанию: Application Support/Attachments.
    static func defaultDirectory() -> URL? {
        FileManager.default.urls(for: .applicationSupportDirectory, in: .userDomainMask).first?
            .appendingPathComponent("Attachments", isDirectory: true)
    }

    /// Новое имя файла с расширением.
    static func newName(extension ext: String) -> String {
        // Расширение без точки.
        let clean = ext.trimmingCharacters(in: CharacterSet(charactersIn: ".")).lowercased()
        return UUID().uuidString.lowercased() + (clean.isEmpty ? "" : ".\(clean)")
    }

    /// Путь файла по имени.
    func url(for name: String) -> URL {
        directory.appendingPathComponent(name)
    }

    /// Записывает данные; имя файла. `fileName` (документ) — файл под исходным именем в своей подпапке: так его
    /// показывают QuickLook и «Поделиться».
    func write(_ data: Data, extension ext: String, fileName: String? = nil) throws -> String {
        // Новое имя.
        let name = try reserve(extension: ext, fileName: fileName)
        try data.write(to: url(for: name), options: .atomic)
        return name
    }

    /// Копирует файл (документ, видео после сжатия); имя файла. `fileName` — как у `write`.
    func copy(from source: URL, fileName: String? = nil) throws -> String {
        // Новое имя с расширением источника.
        let name = try reserve(extension: source.pathExtension, fileName: fileName)
        try FileManager.default.copyItem(at: source, to: url(for: name))
        return name
    }

    /// Новое имя и папки под него: «<uuid>.<ext>» или «<uuid>/<исходное имя>».
    private func reserve(extension ext: String, fileName: String?) throws -> String {
        guard let fileName, !fileName.isEmpty, !fileName.contains("/") else {
            try FileManager.default.createDirectory(at: directory, withIntermediateDirectories: true)
            return Self.newName(extension: ext)
        }
        // Подпапка документа.
        let folder = UUID().uuidString.lowercased()
        try FileManager.default.createDirectory(at: directory.appendingPathComponent(folder, isDirectory: true), withIntermediateDirectories: true)
        return "\(folder)/\(fileName)"
    }

    /// Удаляет файл (и подпапку документа).
    func remove(_ name: String) {
        // Подпапка документа «<uuid>/<имя>».
        let folder = name.split(separator: "/").count == 2 ? String(name.split(separator: "/")[0]) : nil
        try? FileManager.default.removeItem(at: folder.map { directory.appendingPathComponent($0) } ?? url(for: name))
    }

    /// Размер всех файлов (с подпапками документов), байт.
    func totalSize() -> Int {
        guard let files = FileManager.default.enumerator(at: directory, includingPropertiesForKeys: [.fileSizeKey]) else { return 0 }
        return files.compactMap { ($0 as? URL).flatMap { try? $0.resourceValues(forKeys: [.fileSizeKey]).fileSize } }.reduce(0, +)
    }

    /// Удаляет все файлы.
    func removeAll() {
        try? FileManager.default.removeItem(at: directory)
    }
}
