//
//  RecoveryFailure.swift
//  Inly · Резервная фраза
//
//  Что делает: отказы резервной фразы: фраза не подходит, лимит попыток, неверная фраза на телефоне, сеть.
//  Зачем: экраны показывают свой текст на каждый отказ.
//  Связи: бросают BackendSessionClient+Recovery и RecoveryService.
//

import Foundation

/// Отказ резервной фразы.
enum RecoveryFailure: Error, Equatable {
    /// Фраза не подходит: нет такой или уже использована (`recovery_invalid`).
    case invalid
    /// Слишком много попыток (`rate_limited`).
    case rateLimited
    /// Фраза неверна на телефоне (не 12 слов, не из словаря, сумма).
    case badPhrase
    /// Сеть или прочий отказ сервера.
    case failed
}
