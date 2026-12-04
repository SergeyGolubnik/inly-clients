//
// BackupOptions.swift
// Inly iOS · Services · Копия переписки
//
// Что делает: что класть в копию переписки: вложения, видео, предел.
// Зачем: настройки раздела «Копия переписки».
// Связи: BackupService, ChatBackup.
//

import Foundation

/// Что класть в копию.
struct BackupOptions: Equatable {
    /// Вложения (по умолчанию нет).
    var media = false
    /// Видео среди вложений.
    var video = false
    /// Предел вложений, байт.
    var mediaLimit = 2 * 1024 * 1024 * 1024
}
