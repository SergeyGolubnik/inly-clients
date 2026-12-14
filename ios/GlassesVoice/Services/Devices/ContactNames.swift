//
// ContactNames.swift
// Inly iOS · Services · Перенос истории
//
// Что делает: имена контактов (метки и имена из книги) для пакета истории: прочитать на старом телефоне, применить на
// новом — только тем контактам, у которых своей метки ещё нет.
// Зачем: имена живут только на телефоне; без них после переноса и копии все собеседники — «Контакт Inly» (ERR-0091).
// Связи: HistoryUploader / HistoryReader (кадр `labels`), TransferService, BackupService, ContactsStore;
// пара на Kotlin — services/devices/ContactNames.kt.
//

import Foundation

/// Имена контактов для пакета истории.
struct ContactNames {
    /// id контакта → имя на этом телефоне.
    var read: @MainActor () -> [String: String] = { [:] }
    /// Имена из пакета.
    var apply: @MainActor ([String: String]) -> Void = { _ in }
    /// Своё имя профиля на этом телефоне; пусто — нет (ERR-0101).
    var readProfile: @MainActor () -> String = { "" }
    /// Своё имя из пакета; ставится, только если на этом телефоне имени ещё нет.
    var applyProfile: @MainActor (String) -> Void = { _ in }
    /// Ключи эпох каналов (C-0073): канал → эпоха → base64.
    var readChannelKeys: @MainActor () -> [String: [Int: String]] = { [:] }
    /// Ключи эпох из пакета; известные эпохи не меняются.
    var applyChannelKeys: @MainActor ([String: [Int: String]]) -> Void = { _ in }

    /// Имена из `incoming` для контактов без своей метки в `own` (пустая метка — нет метки).
    static func missing(own: [String: String], incoming: [String: String]) -> [String: String] {
        incoming.filter { id, name in !name.isEmpty && (own[id]?.isEmpty ?? true) }
    }
}
