//
//  InMemorySecureStore.swift
//  Inly · Ядро: превью и тесты (DEBUG, iPhone и часы)
//
//  Что делает: хранилище секретов в памяти процесса со счётчиком записей.
//  Зачем: превью и юнит-тесты не должны трогать Keychain симулятора (там кошелёк устройства); счётчик записей
//  проверяет, что ввод токена не пишет секрет на каждый символ.
//  Связи: SecureStoring, AppContainer.preview, AppSettingsTests, PreviewContainerTests.
//

#if DEBUG
import Foundation

/// Секреты в памяти (DEBUG: тесты и превью).
final class InMemorySecureStore: SecureStoring {
    /// Записи по имени.
    private(set) var values: [String: String]
    /// Сколько раз вызывалась запись (для тестов).
    private(set) var writes = 0

    /// Хранилище с начальными записями.
    init(values: [String: String] = [:]) {
        self.values = values
    }

    /// Строка записи `account`.
    func string(for account: String) -> String? {
        values[account]
    }

    /// Записывает или удаляет (пустая строка) запись `account`.
    func set(_ value: String, for account: String) {
        writes += 1
        values[account] = value.isEmpty ? nil : value
    }
}
#endif
