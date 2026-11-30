//
//  E2eKeysFailure.swift
//  Inly · Сквозное шифрование · Сервер
//
//  Что делает: различает два отказа сервера ключей — «сквозное шифрование выключено» и любой другой.
//  Зачем: при `off` движок гасит E2E и работает открыто, при прочих отказах — повторяет позже (C-0049,
//  protocol/e2e.md, код `e2e_off`); набор — как на Android (E2eKeysFailure в E2eKeysBackend.kt).
//  Связи: бросает HTTPE2eKeysBackend; ловит E2eEngine.ready.
//

/// Отказ сервера ключей.
enum E2eKeysFailure: Error, Equatable {
    /// Сервер выключил сквозное шифрование (`e2e_off`).
    case off
    /// Прочий отказ или сеть.
    case failed
}
