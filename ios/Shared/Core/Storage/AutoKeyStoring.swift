//
//  AutoKeyStoring.swift
//  Inly · Core: ключи автоматического возврата
//
//  Что делает: контракт хранилища ключей автоматического возврата.
//  Зачем: логика AutoRestore проверяется без связки ключей (C-0125).
//  Связи: AutoKeyVault, AutoRestore.
//

import Foundation

/// Хранилище ключей автоматического возврата.
protocol AutoKeyStoring {
    /// Все ключи, новые первыми; nil — связка недоступна.
    func list() -> [AutoKey]?
    /// Сохранить или обновить ключ; false — не сохранён.
    func save(_ key: AutoKey) -> Bool
    /// Стереть ключ здесь и на остальных устройствах Apple ID.
    func remove(_ id: String)
}
