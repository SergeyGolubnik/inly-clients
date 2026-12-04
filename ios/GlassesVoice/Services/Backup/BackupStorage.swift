//
// BackupStorage.swift
// Inly iOS · Services · Копия переписки
//
// Что делает: место копии переписки (C-0065, ADR-070 § «Пересмотр»): `Documents/` iCloud-контейнера
// `iCloud.chat.inly.messenger` (скрыт от пользователя в «Файлах»); пути — `<device_id>.inlybak`, `inly-media/<имя>`.
// Запись — во временный файл и замена целиком под NSFileCoordinator; чтение ещё не скачанного iCloud файла — дождаться
// загрузки. Для тестов — та же логика над обычной папкой.
// Зачем: копия без настроек пользователя: iCloud уже включён на iPhone; Apple содержимое не читает (файлы зашифрованы).
// Связи: BackupService; пара на Kotlin — BackupStorage.kt / DriveBackupStorage.kt.
//

import Foundation

/// Место копии.
protocol BackupStorage: AnyObject {
    /// Скопировать `path` в локальный `local`; false — файла нет или не скачался.
    func fetch(_ path: String, to local: URL) -> Bool
    /// Записать `path` из `local` целиком (прежний заменяется только после удачной записи); false — не удалось.
    func put(_ path: String, from local: URL) -> Bool
    /// Имена файлов в `inly-media/`.
    func mediaNames() -> Set<String>
    /// Имена `*.inlybak` в корне.
    func backups() -> [String]
    /// Стереть `path`.
    func delete(_ path: String)
}

