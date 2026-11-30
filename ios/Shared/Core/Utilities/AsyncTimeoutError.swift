//
//  AsyncTimeoutError.swift
//  Inly · Ядро: утилиты (iPhone и часы)
//
//  Что делает: ошибка «операция не уложилась в срок» из `withTimeout`.
//  Зачем: вызывающий отличает таймаут от ошибок самой операции и переводит его в свою ошибку для пользователя
//  (например, таймаут ожидания снимка).
//  Связи: withTimeout (AsyncTimeout.swift), AsyncTimeoutTests.
//

import Foundation

/// Операция не завершилась за отведённое время.
struct AsyncTimeoutError: Error, Equatable {
    /// Срок, который истёк (секунды).
    let seconds: TimeInterval
}
