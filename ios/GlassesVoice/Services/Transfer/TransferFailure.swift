//
// TransferFailure.swift
// Inly iOS · Services · Перенос на новый телефон
//
// Что делает: отказ переноса на новый телефон.
// Зачем: экраны показывают свой текст на каждый отказ.
// Связи: TransferService, BackendSessionClient+Transfer.
//

import Foundation

/// Отказ переноса.
enum TransferFailure: Error, Equatable {
    /// QR просрочен или отменён — показать новый.
    case expired
    /// Не QR переноса.
    case wrongQr
    /// Ключ нового телефона уже чей-то (`key_in_use`).
    case keyInUse
    /// Переносить можно только с телефона (`phone_only`).
    case phoneOnly
    /// Сеть.
    case network
    /// Прочее.
    case failed
}
