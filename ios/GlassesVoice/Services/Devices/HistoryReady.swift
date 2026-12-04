//
// HistoryReady.swift
// Inly iOS · Services · Устройства
//
// Что делает: готовый пакет истории этому устройству (id, части, ключ пакета).
// Зачем: приём пакета переноса (C-0065).
// Связи: HistoryDownloader, TransferService.
//

import Foundation

/// Готовый пакет.
struct HistoryReady: Equatable {
    /// Id пакета.
    let id: String
    /// Частей.
    let parts: Int
    /// Ключ пакета `{epk, iv, ct}`.
    let box: [String: String]
}
