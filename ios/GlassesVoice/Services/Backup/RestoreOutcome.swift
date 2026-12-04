//
// RestoreOutcome.swift
// Inly iOS · Services · Копия переписки
//
// Что делает: итог возврата переписки из копии.
// Зачем: экран восстановления показывает, что стало с перепиской.
// Связи: BackupService, ChatBackup.
//

import Foundation

/// Итог восстановления.
enum RestoreOutcome: Equatable {
    /// Переписка в базе.
    case imported(messages: Int, files: Int)
    /// Копии нет.
    case notFound
    /// Фраза не подходит.
    case wrongPhrase
    /// Файл испорчен.
    case corrupt
    /// Восстановления по фразе не было.
    case noPhraseKey
    /// iCloud недоступен.
    case noAccess
}
