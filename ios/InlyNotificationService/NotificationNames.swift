//
//  NotificationNames.swift
//  Inly iOS · общий код приложения и расширения уведомлений (C-0038)
//
//  Что делает: приложение зеркалит в App Group метки контактов («Как записать?») и связки с телефонной книгой;
//  расширение уведомлений по `contact_id` пуша находит имя: из книги (CNContactStore, право общее с приложением),
//  иначе метку. Имена из книги на диск не пишутся (ADR-043), сервер имён не знает (ADR-016).
//  Связи: ContactsStore (метки), PhoneContactsStore (связки), NotificationService (заголовок пуша).
//

import Contacts
import Foundation

/// Имена контактов для уведомлений.
enum NotificationNames {
    /// Общий контейнер приложения и расширения.
    static let appGroup = "group.chat.inly.messenger"
    /// Метки контактов: id → имя.
    static let labelsKey = "contactLabels"
    /// Связки id Inly → CNContact.identifier.
    static let linksKey = "contactLinks.v1"

    /// Общие настройки; без App Group (тесты, превью) — `nil`.
    static var shared: UserDefaults? { UserDefaults(suiteName: appGroup) }

    /// Записывает метки контактов в общий контейнер.
    static func mirror(labels: [String: String]) {
        shared?.set(labels, forKey: labelsKey)
    }

    /// Записывает связки с книгой в общий контейнер.
    static func mirror(links: [String: String]) {
        shared?.set(links, forKey: linksKey)
    }

    /// Имя контакта для заголовка: книга → метка; нет — `nil`.
    static func name(contactID: String, defaults: UserDefaults? = shared) -> String? {
        guard let defaults else { return nil }
        if let identifier = (defaults.dictionary(forKey: linksKey) as? [String: String])?[contactID],
           let name = phoneName(identifier: identifier) {
            return name
        }
        let label = (defaults.dictionary(forKey: labelsKey) as? [String: String])?[contactID]?
            .trimmingCharacters(in: .whitespacesAndNewlines)
        return (label?.isEmpty ?? true) ? nil : label
    }

    /// Полное имя карточки книги; без права на контакты — `nil`.
    private static func phoneName(identifier: String) -> String? {
        let status = CNContactStore.authorizationStatus(for: .contacts)
        guard status == .authorized || status == .limited else { return nil }
        let keys = [CNContactFormatter.descriptorForRequiredKeys(for: .fullName)]
        guard let contact = try? CNContactStore().unifiedContact(withIdentifier: identifier, keysToFetch: keys),
              let name = CNContactFormatter.string(from: contact, style: .fullName)?
                  .trimmingCharacters(in: .whitespacesAndNewlines), !name.isEmpty else { return nil }
        return name
    }
}
