//
//  KeychainCompatibilityTests.swift
//  Inly · Юнит-тесты: совместимость Keychain
//
//  Что делает: прежний код Keychain (копия `KeychainStore` до рефакторинга — «удалить и добавить») пишет, новый
//  (`SecItemUpdate` → `SecItemAdd`) читает — и наоборот — для записей `device.id` и `device.token`.
//  Зачем: это кошелёк пользователя: UUID устройства и токен устройства; если новая версия не прочтёт запись старой,
//  пользователь получит новый пустой кошелёк. Тест работает в отдельном сервисе Keychain — настоящий кошелёк
//  симулятора не трогается; сервис по умолчанию проверяется отдельно.
//  Связи: KeychainStore, StorageKeys.Keychain, DeviceIdentity.
//

import Security
import XCTest
@testable import GlassesVoice

/// Прежний и новый код Keychain читают записи друг друга.
final class KeychainCompatibilityTests: XCTestCase {
    /// Сервис Keychain теста (не сервис приложения).
    private let service = "chat.inly.messenger.tests.keychain-compat"
    /// Записи кошелька, которые проверяются.
    private let accounts = [StorageKeys.Keychain.deviceId, StorageKeys.Keychain.deviceToken]

    /// Убирает записи теста.
    override func tearDown() {
        for account in accounts { LegacyKeychainStore.set("", account: account, service: service) }
        super.tearDown()
    }

    /// Имена записей и сервис по умолчанию не изменились.
    func testKeysAndServiceAreUnchanged() {
        XCTAssertEqual(KeychainStore().service, StorageKeys.Keychain.service)
        XCTAssertEqual(accounts, ["device.id", "device.token"])
    }

    /// Прежний код пишет — новый читает и перезаписывает на месте.
    func testNewCodeReadsAndUpdatesLegacyItems() {
        // Новое хранилище в сервисе теста.
        let store = KeychainStore(service: service)
        for account in accounts {
            // Значение, записанное прежним кодом.
            let legacy = UUID().uuidString.lowercased()
            LegacyKeychainStore.set(legacy, account: account, service: service)
            XCTAssertEqual(store.string(for: account), legacy, account)
            // Новое значение поверх прежней записи.
            let updated = UUID().uuidString.lowercased()
            store.set(updated, for: account)
            XCTAssertEqual(LegacyKeychainStore.get(account: account, service: service), updated, account)
        }
    }

    /// Новый код пишет — прежний читает; пустая строка удаляет запись для обоих.
    func testLegacyCodeReadsNewItems() {
        // Новое хранилище в сервисе теста.
        let store = KeychainStore(service: service)
        for account in accounts {
            // Значение, записанное новым кодом.
            let value = UUID().uuidString.lowercased()
            store.set(value, for: account)
            XCTAssertEqual(LegacyKeychainStore.get(account: account, service: service), value, account)
            LegacyKeychainStore.set(value + "-legacy", account: account, service: service)
            XCTAssertEqual(store.string(for: account), value + "-legacy", account)
            store.set("", for: account)
            XCTAssertNil(LegacyKeychainStore.get(account: account, service: service), account)
            XCTAssertNil(store.string(for: account), account)
        }
    }
}

/// Копия `KeychainStore` до рефакторинга 24.09 (с сервисом-параметром) — эталон формата записей.
private enum LegacyKeychainStore {
    /// Читает строку записи `account`; `nil`, если записи нет.
    static func get(account: String, service: String) -> String? {
        // Запрос одной записи с данными.
        let query: [String: Any] = [
            kSecClass as String: kSecClassGenericPassword,
            kSecAttrService as String: service,
            kSecAttrAccount as String: account,
            kSecReturnData as String: true,
            kSecMatchLimit as String: kSecMatchLimitOne,
        ]
        // Найденная запись.
        var item: CFTypeRef?
        guard SecItemCopyMatching(query as CFDictionary, &item) == errSecSuccess,
              let data = item as? Data else { return nil }
        return String(data: data, encoding: .utf8)
    }

    /// Записывает строку в запись `account` (удаляет старую); пустая строка — просто удаление.
    static func set(_ value: String, account: String, service: String) {
        // Атрибуты, которые определяют запись.
        let base: [String: Any] = [
            kSecClass as String: kSecClassGenericPassword,
            kSecAttrService as String: service,
            kSecAttrAccount as String: account,
        ]
        SecItemDelete(base as CFDictionary)
        guard !value.isEmpty, let data = value.data(using: .utf8) else { return }
        // Атрибуты новой записи: данные и доступность.
        var attributes = base
        attributes[kSecValueData as String] = data
        attributes[kSecAttrAccessible as String] = kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly
        SecItemAdd(attributes as CFDictionary, nil)
    }
}
