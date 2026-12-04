//
// BackupOutcome.swift
// Inly iOS · Services · Копия переписки
//
// Что делает: итог записи копии переписки.
// Зачем: экран показывает, почему копия не записалась.
// Связи: BackupService, ChatBackup.
//

import Foundation

/// Итог записи копии.
enum BackupOutcome: Equatable {
    /// Записана: время (с 1970) и вложений в копии.
    case saved(createdAt: Int, mediaFiles: Int)
    /// Нет резервной фразы — не пишем.
    case noPhrase
    /// Телефон ещё без учётной записи.
    case noAccount
    /// iCloud недоступен (выключен, нет входа).
    case noAccess
    /// Облако не записало.
    case failed
}
