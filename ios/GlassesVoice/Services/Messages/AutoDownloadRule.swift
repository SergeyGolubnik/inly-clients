//
//  AutoDownloadRule.swift
//  Inly · Сервисы / Сообщения
//
//  Что делает: правило автозагрузки вложений одного вида — по Wi‑Fi и сотовой, только по Wi‑Fi или никогда.
//  Зачем: Ф9b, «Данные и хранилище» как в WhatsApp (по умолчанию: фото — всегда, видео и документы — по Wi‑Fi).
//  Значения `rawValue` — данные пользователей (ContactsStore).
//  Связи: ContactsStore (правила), AppContainer (решение для MessagesService), SettingsStorageScreen (выбор).
//

import Foundation

/// Правило автозагрузки.
enum AutoDownloadRule: String, CaseIterable, Identifiable {
    /// По Wi‑Fi и сотовой, только по Wi‑Fi, никогда.
    case always, wifi, never

    /// Идентификатор для списков SwiftUI.
    var id: String { rawValue }

    /// Скачивать ли сейчас: `onWiFi` — сеть без оплаты трафика (Wi‑Fi, кабель).
    func allows(onWiFi: Bool) -> Bool {
        switch self {
        case .always: return true
        case .wifi: return onWiFi
        case .never: return false
        }
    }
}
