//
// WrappedKey.swift
// Inly iOS · Services · Копия переписки
//
// Что делает: обёрнутый ключ `{iv, ct}` копии переписки (C-0065).
// Зачем: одна форма для обёрток MBK и DK, как в protocol/history-transfer.md.
// Связи: BackupCrypto, BackupKeyStore, BackupHeader.
//

import Foundation

/// Обёрнутый ключ `{iv, ct}` (base64url; ct — шифротекст ‖ тег).
struct WrappedKey: Codable, Equatable {
    /// Вектор, 12 байт.
    let iv: String
    /// Шифротекст и тег.
    let ct: String
}
