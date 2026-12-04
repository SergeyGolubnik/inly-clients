//
// BackupReadResult.swift
// Inly iOS · Services · Копия переписки
//
// Что делает: итог чтения файла копии.
// Зачем: восстановление различает «не та фраза» и «повреждена».
// Связи: BackupFile, BackupService.
//

import Foundation

/// Итог чтения копии.
enum BackupReadResult {
    /// Открыта: заголовок и MBK.
    case opened(BackupHeader, mbk: Data)
    /// Не файл копии.
    case notBackup
    /// Фраза не подходит.
    case wrongKey
    /// Обрезан или испорчен.
    case corrupt
}
