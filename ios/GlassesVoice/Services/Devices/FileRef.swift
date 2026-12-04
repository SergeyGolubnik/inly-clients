//
// FileRef.swift
// Inly iOS · Services · Устройства
//
// Что делает: ссылка на вложение копии в облаке (кадр `file_ref`).
// Зачем: вложения копии лежат отдельными файлами со своим ключом.
// Связи: HistoryReader, HistoryUploader, BackupService.
//

import Foundation

/// Ссылка на вложение копии в облаке: файл `inly-media/<object>`, свой ключ.
struct FileRef: Equatable {
    /// Контакт сообщения.
    let contactID: String
    /// Сообщение.
    let messageID: String
    /// Имя файла в `inly-media/`.
    let object: String
    /// Ключ файла, base64url.
    let key: String
    /// Размер открытого файла, байт.
    let size: Int

    /// Кадр `file_ref`.
    var frame: [String: Any] {
        ["type": "file_ref", "contact_id": contactID, "message_id": messageID, "object": object, "key": key, "size": size]
    }
}
