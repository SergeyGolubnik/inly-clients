//
// BackupHeader.swift
// Inly iOS · Services · Копия переписки
//
// Что делает: заголовок файла копии `.inlybak` (версия, время, устройство, обёртки, DK, части).
// Зачем: JSON-поля как в protocol/history-transfer.md § «Файл копии».
// Связи: BackupFile, BackupService.
//

import Foundation

/// Заголовок копии.
struct BackupHeader: Codable, Equatable {
    /// Версия формата.
    var version = 1
    /// Время копии, с 1970.
    let createdAt: Int
    /// Устройство копии.
    let deviceID: String
    /// Обёртки MBK.
    var wraps: [BackupWrap]
    /// DK под MBK.
    let dataKey: WrappedKey
    /// Частей тела.
    let parts: Int

    /// Имена полей JSON.
    enum CodingKeys: String, CodingKey {
        /// Поля с тем же именем.
        case version, wraps, parts
        /// Время копии.
        case createdAt = "created_at"
        /// Устройство копии.
        case deviceID = "device_id"
        /// DK под MBK.
        case dataKey = "data_key"
    }
}
