//
//  AutoKeyVault.swift
//  Inly · Core: ключи автоматического возврата
//
//  Что делает: хранит ключи автоматического возврата в «Связке ключей iCloud»: по записи на учётную запись.
//  Зачем: новый iPhone с тем же Apple ID получает ключ сам, вводить нечего (C-0125, ADR-114). iCloud хранит такие
//  записи со сквозным шифрованием; если связка в iCloud выключена, запись остаётся только на этом телефоне.
//  Связи: AutoRestore, KeychainStore (удаление аккаунта); protocol/recovery.md. Аналог Android: BlockStoreVault.kt.
//

import Foundation
import Security

/// Ключи в «Связке ключей iCloud».
struct AutoKeyVault: AutoKeyStoring {
    /// Сервис записей: отдельный, чтобы обычные записи приложения с ними не смешивались.
    let service: String

    /// Хранилище на сервисе `service` (по умолчанию — боевой; тесты передают свой).
    init(service: String = AutoKeyVault.service(for: StorageKeys.Keychain.service)) {
        self.service = service
    }

    /// Имя сервиса рядом с сервисом обычных записей.
    static func service(for base: String) -> String { base + ".auto" }

    /// Содержимое записи; `recovery_id` — в имени.
    private struct Entry: Codable {
        /// Секрет.
        let secret: Data
        /// Имя владельца.
        let name: String
        /// Когда сохранён.
        let savedAt: Date
    }

    /// Атрибуты синхронизируемых записей этого сервиса.
    private var base: [String: Any] {
        [kSecClass as String: kSecClassGenericPassword, kSecAttrService as String: service,
         kSecAttrSynchronizable as String: true]
    }

    /// Атрибуты записи `id`.
    private func query(_ id: String) -> [String: Any] {
        base.merging([kSecAttrAccount as String: id]) { $1 }
    }

    /// Все ключи, новые первыми; nil — связка недоступна.
    func list() -> [AutoKey]? {
        var query = base
        query[kSecReturnAttributes as String] = true
        query[kSecReturnData as String] = true
        query[kSecMatchLimit as String] = kSecMatchLimitAll
        var result: CFTypeRef?
        let status = SecItemCopyMatching(query as CFDictionary, &result)
        if status == errSecItemNotFound { return [] }
        guard status == errSecSuccess, let rows = result as? [[String: Any]] else {
            AppLog.trace(.error, "авто-ключ: чтение не удалось (OSStatus \(status))")
            return nil
        }
        return rows.compactMap { row in
            guard let id = row[kSecAttrAccount as String] as? String, let data = row[kSecValueData as String] as? Data,
                  let entry = try? JSONDecoder().decode(Entry.self, from: data), entry.secret.count == 16 else { return nil }
            return AutoKey(id: id, entropy: entry.secret, name: entry.name, savedAt: entry.savedAt)
        }
        .sorted { $0.savedAt > $1.savedAt }
    }

    /// Обновить запись или добавить новую.
    func save(_ key: AutoKey) -> Bool {
        guard let data = try? JSONEncoder().encode(Entry(secret: key.entropy, name: key.name, savedAt: key.savedAt)) else { return false }
        var status = SecItemUpdate(query(key.id) as CFDictionary, [kSecValueData as String: data] as CFDictionary)
        if status == errSecItemNotFound {
            var attributes = query(key.id)
            attributes[kSecValueData as String] = data
            // Без ThisDeviceOnly: такие записи в iCloud не уходят.
            attributes[kSecAttrAccessible as String] = kSecAttrAccessibleAfterFirstUnlock
            status = SecItemAdd(attributes as CFDictionary, nil)
        }
        if status != errSecSuccess { AppLog.trace(.error, "авто-ключ: запись не удалась (OSStatus \(status))") }
        return status == errSecSuccess
    }

    /// Стереть запись; её может и не быть.
    func remove(_ id: String) {
        let status = SecItemDelete(query(id) as CFDictionary)
        if status != errSecSuccess, status != errSecItemNotFound {
            AppLog.trace(.error, "авто-ключ: удаление не удалось (OSStatus \(status))")
        }
    }
}
