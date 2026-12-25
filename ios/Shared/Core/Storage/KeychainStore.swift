//
//  KeychainStore.swift
//  Inly · Ядро: хранилище
//
//  Что делает: строковые секреты в Keychain приложения (сервис `StorageKeys.Keychain.service`), доступные после
//  первой разблокировки и только на этом устройстве; проверяет OSStatus каждой операции и пишет сбои в журнал.
//  Зачем: здесь лежат UUID устройства и токен устройства — это кошелёк пользователя; запись обновляется на месте
//  (`SecItemUpdate`, при отсутствии — `SecItemAdd`), а не «удалить и добавить», чтобы сбой между двумя вызовами не
//  оставил устройство без UUID (рефакторинг 24.09). Формат записей прежний — совместимость проверяет
//  KeychainCompatibilityTests (прежний код пишет → новый читает и наоборот).
//  Связи: SecureStoring, AppSettings (секреты настроек), DeviceIdentity (статические `get`/`set`), StorageKeys, AppLog.
//

import Foundation
import Security

/// Строковые секреты в Keychain приложения.
struct KeychainStore: SecureStoring {
    /// Сервис всех записей приложения (значение по умолчанию не менять — потеря кошелька и секретов).
    let service: String

    /// Хранилище записей сервиса `service` (по умолчанию — сервис приложения).
    init(service: String = StorageKeys.Keychain.service) {
        self.service = service
    }

    /// Атрибуты, которые определяют запись `account`.
    private func baseQuery(_ account: String) -> [String: Any] {
        [
            kSecClass as String: kSecClassGenericPassword,
            kSecAttrService as String: service,
            kSecAttrAccount as String: account,
        ]
    }

    /// Читает строку записи `account`; `nil`, если записи нет (сбой чтения — в журнал).
    func string(for account: String) -> String? {
        // Запрос одной записи с данными.
        var query = baseQuery(account)
        query[kSecReturnData as String] = true
        query[kSecMatchLimit as String] = kSecMatchLimitOne
        // Найденная запись.
        var item: CFTypeRef?
        // Итог чтения.
        let status = SecItemCopyMatching(query as CFDictionary, &item)
        guard status == errSecSuccess, let data = item as? Data else {
            if status != errSecItemNotFound, status != errSecSuccess { report("чтение", account, status) }  // журнал
            return nil
        }
        return String(data: data, encoding: .utf8)
    }

    /// Записывает строку в запись `account`: обновляет существующую или добавляет новую; пустая строка — удаление.
    func set(_ value: String, for account: String) {
        guard !value.isEmpty, let data = value.data(using: .utf8) else {
            // Итог удаления (записи могло и не быть).
            let status = SecItemDelete(baseQuery(account) as CFDictionary)
            if status != errSecSuccess, status != errSecItemNotFound { report("удаление", account, status) }  // журнал
            return
        }
        // Итог обновления существующей записи.
        let updated = SecItemUpdate(baseQuery(account) as CFDictionary, [kSecValueData as String: data] as CFDictionary)
        if updated == errSecSuccess { return }
        guard updated == errSecItemNotFound else {
            report("обновление", account, updated)  // журнал
            return
        }
        // Атрибуты новой записи: данные и доступность (как у прежнего кода).
        var attributes = baseQuery(account)
        attributes[kSecValueData as String] = data
        attributes[kSecAttrAccessible as String] = kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly
        // Итог добавления.
        let added = SecItemAdd(attributes as CFDictionary, nil)
        if added != errSecSuccess { report("добавление", account, added) }  // журнал
    }

    /// Подтверждённое удаление аккаунта: только ключи транспорта и копии в сервисе этой установки.
    /// Для динамических имён сеансов и вложений запрашиваем только атрибуты, без содержимого.
    func removeDeletedAccountKeys() {
        let query: [String: Any] = [
            kSecClass as String: kSecClassGenericPassword,
            kSecAttrService as String: service,
            kSecReturnAttributes as String: true,
            kSecMatchLimit as String: kSecMatchLimitAll,
        ]
        var result: CFTypeRef?
        let status = SecItemCopyMatching(query as CFDictionary, &result)
        if status == errSecSuccess, let rows = result as? [[String: Any]] {
            for row in rows {
                guard let account = row[kSecAttrAccount as String] as? String, account.hasPrefix("e2e.") else { continue }
                set("", for: account)
            }
        } else if status != errSecItemNotFound {
            report("поиск ключей", "e2e", status)  // журнал
        }
        set("", for: StorageKeys.Keychain.backupKey)
        set("", for: StorageKeys.Keychain.backupPhraseWrap)
        set("", for: StorageKeys.Keychain.backupAutoKey)
        // Удалённый аккаунт не должен предлагаться на новом телефоне: ключ уходит и из iCloud (C-0125).
        let vault = AutoKeyVault(service: AutoKeyVault.service(for: service))
        for account in [StorageKeys.Keychain.autoRecoveryId, StorageKeys.Keychain.autoRecoveryPending] {
            if let id = string(for: account) { vault.remove(id) }
            set("", for: account)
        }
        set("", for: StorageKeys.Keychain.autoRecoveryOwner)
    }

    /// Пишет сбой операции Keychain в журнал (без значения секрета).
    private func report(_ operation: String, _ account: String, _ status: OSStatus) {
        AppLog.trace(.error, "Keychain: \(operation) «\(account)» не удалось (OSStatus \(status))")
    }

    // MARK: - Статический доступ (DeviceIdentity в зоне Backend до перехода на внедрение)

    /// Читает запись `account` сервиса приложения.
    static func get(account: String) -> String? {
        KeychainStore().string(for: account)
    }

    /// Записывает строку в запись `account` сервиса приложения; пустая строка — удаление.
    static func set(_ value: String, account: String) {
        KeychainStore().set(value, for: account)
    }
}
