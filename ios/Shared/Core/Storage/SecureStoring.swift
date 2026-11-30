//
//  SecureStoring.swift
//  Inly · Ядро: хранилище
//
//  Что делает: протокол хранилища строковых секретов (токен владельца, ключ OpenAI, идентичность устройства).
//  Зачем: настройки получают хранилище через init — в тестах и превью подставляется хранилище в памяти, настоящий
//  Keychain симулятора (и кошелёк) не трогается (ADR-0009).
//  Связи: KeychainStore (Keychain), InMemorySecureStore (DEBUG: тесты и превью), AppSettings, AppContainer.
//

import Foundation

/// Хранилище строковых секретов по имени записи.
protocol SecureStoring {
    /// Строка записи `account`; `nil`, если записи нет или она не читается.
    func string(for account: String) -> String?
    /// Записывает строку в запись `account`; пустая строка удаляет запись.
    func set(_ value: String, for account: String)
}
