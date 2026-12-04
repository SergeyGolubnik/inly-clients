//
// TransferStage.swift
// Inly iOS · Services · Перенос на новый телефон
//
// Что делает: этап переноса на новый телефон — для экрана.
// Зачем: экраны показывают ход переноса.
// Связи: TransferService.
//

import Foundation

/// Этап переноса — для экрана.
enum TransferStage: Equatable {
    /// Новый: QR на экране.
    case waitingScan
    /// Старый собирает и отправляет переписку.
    case sending
    /// Передача учётной записи.
    case handover
    /// Новый: скачивает и разбирает переписку.
    case importing
    /// Готово.
    case done
}
