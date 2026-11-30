//
//  PhoneContactsStore.swift
//  Inly iOS · Services · Communication
//
//  Что делает: «Сохранить в контакты» — URL-поле `https://inly.chat/u/<id>` с подписью «Inly» в новом или выбранном
//  пользователем контакте телефона (CNContactStore); снятие связки; разбор ссылки `/u/<id>`.
//  Зачем: собеседник Inly виден в «Контактах» (C-0018). Связка «контакт Inly ↔ CNContact.identifier» хранится только
//  на телефоне (ADR-042), на сервер не уходит; право на контакты спрашивается по кнопке, без него всё работает.
//  Ограничение iOS: кнопки «Написать в Inly» в карточке нет — только ссылка и звонок через CallKit (parity.md).
//  Связи: GlassesVoiceApp (`/u/` и INStartCallIntent), AppNavigation, CallKitBridge (handle = id контакта).
//

import Contacts
import Foundation

/// Записи Inly в «Контактах» телефона.
final class PhoneContactsStore: @unchecked Sendable {
    /// Подпись URL-поля.
    static let label = "Inly"
    /// Путь визитки: `/u/<id>`.
    static let pathPrefix = "u"

    private let store = CNContactStore()
    private let defaults: UserDefaults
    private let key = "contactLinks.v1"
    private let createdKey = "contactLinks.created.v1"

    init(defaults: UserDefaults = .standard) {
        self.defaults = defaults
        // Связки — расширению уведомлений (C-0038), только для настоящих настроек.
        if defaults === UserDefaults.standard { NotificationNames.mirror(links: links) }
    }

    /// Ссылка визитки контакта Inly.
    static func url(contactID: String) -> String { "https://inly.chat/\(pathPrefix)/\(contactID)" }

    /// Id контакта Inly из ссылки `https://inly.chat/u/<id>` или `inly://u/<id>`; чужая — `nil`.
    static func contactID(from url: URL) -> String? {
        let scheme = url.scheme?.lowercased()
        let parts: [String]
        if scheme == PushLink.urlScheme {
            guard url.host()?.lowercased() == pathPrefix else { return nil }
            parts = url.pathComponents.filter { $0 != "/" }
        } else {
            guard scheme == "https", let host = url.host()?.lowercased(), InviteLinkParser.hosts.contains(host)
            else { return nil }
            let all = url.pathComponents.filter { $0 != "/" }
            guard all.count == 2, all[0].lowercased() == pathPrefix else { return nil }
            parts = [all[1]]
        }
        guard parts.count == 1, let id = parts.first, !id.isEmpty, id.count <= 64,
              id.allSatisfy({ $0.isLetter || $0.isNumber || $0 == "-" || $0 == "_" }) else { return nil }
        return id
    }

    /// Контакт Inly уже записан в телефон. Контакт удалили в «Контактах» — связка забывается; без права на чтение
    /// верим сохранённой связке.
    func isSaved(contactID: String) -> Bool {
        guard let identifier = links[contactID] else { return false }
        let status = CNContactStore.authorizationStatus(for: .contacts)
        guard status == .authorized || status == .limited else { return true }
        let keys = [CNContactIdentifierKey as CNKeyDescriptor]
        if (try? store.unifiedContact(withIdentifier: identifier, keysToFetch: keys)) != nil { return true }
        forget(contactID: contactID)
        return false
    }

    /// Доступ только к выбранным контактам (iOS 18+): выбор существующего — через `contactAccessPicker`.
    var isLimitedAccess: Bool { CNContactStore.authorizationStatus(for: .contacts) == .limited }

    /// Спрашивает право на контакты (системный запрос — только по кнопке).
    func requestAccess() async -> Bool {
        switch CNContactStore.authorizationStatus(for: .contacts) {
        case .authorized, .limited: return true
        case .notDetermined: return (try? await store.requestAccess(for: .contacts)) ?? false
        default: return false
        }
    }

    /// Записывает контакт Inly: в [existingIdentifier] (выбран пользователем) или новым контактом с именем [name].
    func save(contactID: String, name: String, existingIdentifier: String? = nil) throws {
        let request = CNSaveRequest()
        let value = CNLabeledValue(label: Self.label, value: Self.url(contactID: contactID) as NSString)
        let identifier: String
        if let existingIdentifier {
            // Недоступный контакт (ограниченный доступ) — ошибка, а не тихое создание нового.
            let found = try store.unifiedContact(withIdentifier: existingIdentifier,
                                                 keysToFetch: [CNContactUrlAddressesKey as CNKeyDescriptor])
            let contact = found.mutableCopy() as! CNMutableContact // swiftlint:disable:this force_cast
            contact.urlAddresses.removeAll { ($0.value as String) == Self.url(contactID: contactID) }
            contact.urlAddresses.append(value)
            request.update(contact)
            identifier = contact.identifier
        } else {
            let contact = CNMutableContact()
            contact.givenName = name
            contact.urlAddresses = [value]
            request.add(contact, toContainerWithIdentifier: nil)
            identifier = contact.identifier
        }
        try store.execute(request)
        var all = links
        all[contactID] = identifier
        links = all
        var mine = created
        if existingIdentifier == nil { mine.insert(contactID) } else { mine.remove(contactID) }
        created = mine
    }

    /// Снимает связку: из контакта телефона уходит ссылка Inly. Контакт, созданный нами, удаляется целиком, если
    /// пользователь ничего в него не добавил (как на Android, ERR-0032); чужой или дополненный — остаётся.
    func remove(contactID: String) {
        guard let identifier = links[contactID] else { return }
        let wasCreated = created.contains(contactID)
        forget(contactID: contactID)
        let keys = [CNContactUrlAddressesKey, CNContactPhoneNumbersKey, CNContactEmailAddressesKey,
                    CNContactPostalAddressesKey, CNContactInstantMessageAddressesKey] as [CNKeyDescriptor]
        guard let found = try? store.unifiedContact(withIdentifier: identifier, keysToFetch: keys) else { return }
        let contact = found.mutableCopy() as! CNMutableContact // swiftlint:disable:this force_cast
        contact.urlAddresses.removeAll { ($0.value as String) == Self.url(contactID: contactID) }
        let bare = contact.urlAddresses.isEmpty && contact.phoneNumbers.isEmpty && contact.emailAddresses.isEmpty
            && contact.postalAddresses.isEmpty && contact.instantMessageAddresses.isEmpty
        let request = CNSaveRequest()
        if wasCreated, bare { request.delete(contact) } else { request.update(contact) }
        try? store.execute(request)
    }

    /// Забывает связку без правки «Контактов».
    private func forget(contactID: String) {
        var all = links
        all.removeValue(forKey: contactID)
        links = all
        var mine = created
        mine.remove(contactID)
        created = mine
    }

    /// Контакты Inly, для которых мы сами создали контакт телефона («Новый контакт»).
    private var created: Set<String> {
        get { Set(defaults.stringArray(forKey: createdKey) ?? []) }
        set { defaults.set(Array(newValue), forKey: createdKey) }
    }

    /// Карточки телефонной книги, связанные с контактами Inly: имя и фото (C-0018, ADR-043). Без права — пусто.
    func readLinked() -> [String: (name: String, image: Data?)] {
        let status = CNContactStore.authorizationStatus(for: .contacts)
        guard status == .authorized || status == .limited else { return [:] }
        let keys = [CNContactFormatter.descriptorForRequiredKeys(for: .fullName),
                    CNContactThumbnailImageDataKey as CNKeyDescriptor]
        var result: [String: (name: String, image: Data?)] = [:]
        for (contactID, identifier) in links {
            guard let contact = try? store.unifiedContact(withIdentifier: identifier, keysToFetch: keys),
                  let name = CNContactFormatter.string(from: contact, style: .fullName)?
                      .trimmingCharacters(in: .whitespacesAndNewlines), !name.isEmpty else { continue }
            result[contactID] = (name, contact.thumbnailImageData)
        }
        return result
    }

    /// Связки `id Inly → CNContact.identifier`.
    private var links: [String: String] {
        get { defaults.dictionary(forKey: key) as? [String: String] ?? [:] }
        set {
            defaults.set(newValue, forKey: key)
            if defaults === UserDefaults.standard { NotificationNames.mirror(links: newValue) }
        }
    }
}
