//
// PhoneWipe.swift
// Inly iOS · Services · Перенос на новый телефон
//
// Что делает: стирает всё приложение на этом iPhone, как после установки (ERR-0092): настройки UserDefaults, все
// записи Keychain приложения, файлы Documents / Application Support / Caches / tmp. Оставляет метку: при следующем
// запуске стирание повторяется до создания контейнера — живые сервисы этого запуска могли что-то дописать.
// Зачем: после переноса учётная запись на новом телефоне; старый должен открыться онбордингом без кода-пароля, имени,
// фразы и ключей. Копия в iCloud не трогается — её продолжает новый телефон (тот же device_id).
// Связи: TransferService.eraseThisPhone, GlassesVoiceApp.init; пара на Android — clearApplicationUserData (ServicesGraph).
//

import Foundation
import Security
import UserNotifications

/// Полное стирание приложения на телефоне.
enum PhoneWipe {
    /// Метка «стереть при запуске» — в Library, которую стирание не трогает целиком.
    private static var marker: URL {
        FileManager.default.urls(for: .libraryDirectory, in: .userDomainMask)[0].appendingPathComponent("inly-wipe-pending")
    }

    /// Стереть сейчас и повторить при следующем запуске.
    static func eraseAll() {
        wipe()
        FileManager.default.createFile(atPath: marker.path, contents: Data())
    }

    /// Запуск: метка есть — стереть до того, как что-либо прочитает настройки, и снять метку.
    static func runIfPending() {
        guard FileManager.default.fileExists(atPath: marker.path) else { return }
        wipe()
        try? FileManager.default.removeItem(at: marker)
    }

    /// Само стирание.
    private static func wipe() {
        // Напоминания календаря с названиями событий хранит система, а не папка приложения.
        UNUserNotificationCenter.current().removeAllPendingNotificationRequests()
        if let bundle = Bundle.main.bundleIdentifier {
            UserDefaults.standard.removePersistentDomain(forName: bundle)
            UserDefaults.standard.synchronize()
        }
        // Записи iCloud не трогаем: после переноса там уже ключ нового телефона (C-0125). Свой ключ стёр `AutoRestore.forget`.
        for itemClass in [kSecClassGenericPassword, kSecClassInternetPassword, kSecClassKey, kSecClassCertificate, kSecClassIdentity] {
            SecItemDelete([kSecClass: itemClass, kSecAttrSynchronizable: false] as CFDictionary)
        }
        let manager = FileManager.default
        let folders: [URL] = [.documentDirectory, .applicationSupportDirectory, .cachesDirectory]
            .compactMap { manager.urls(for: $0, in: .userDomainMask).first } + [manager.temporaryDirectory]
        for folder in folders {
            for item in (try? manager.contentsOfDirectory(at: folder, includingPropertiesForKeys: nil)) ?? [] {
                try? manager.removeItem(at: item)
            }
        }
    }
}
