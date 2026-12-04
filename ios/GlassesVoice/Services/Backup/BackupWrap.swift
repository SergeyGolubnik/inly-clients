//
// BackupWrap.swift
// Inly iOS · Services · Копия переписки
//
// Что делает: обёртка MBK в заголовке копии (`type`, `iv`, `ct`).
// Зачем: заголовок держит обёртки разных видов (сейчас — ключом фразы).
// Связи: BackupFile, BackupKeyStore.
//

import Foundation

/// Обёртка MBK в заголовке.
struct BackupWrap: Codable, Equatable {
    /// Вид обёртки (`phrase`).
    let type: String
    /// Вектор.
    let iv: String
    /// Шифротекст и тег.
    let ct: String
}
