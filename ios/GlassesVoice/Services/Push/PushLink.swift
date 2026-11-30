//
//  PushLink.swift
//  Inly · Пуш-уведомления
//
//  Что делает: куда ведёт касание пуша — поле `sova.link` сообщения сервера (вкладка, настройки).
//  Зачем: пуш-уведомления (владелец 26.09, ADR-0018): касание открывает своё место, а не главный экран.
//  Значения — общие с сервером (`backend/lib/push.mjs`, LINKS); неизвестное значение — просто открыть приложение.
//  Те же места открывает ссылка `inly://<место>` — для событий App Store и рекламы (план скриншотов следующей
//  версии, фаза 5; 07.10): `inly://conversation` — «Общение».
//  Связи: PushTap (разбор сообщения), PushService (`onLink`), AppNavigation (переход), GlassesVoiceApp (`onOpenURL`).
//

import Foundation

/// Место в приложении, куда ведёт пуш.
enum PushLink: String, CaseIterable {
    /// Вкладка «Общение» (2.0, `inly://communication`).
    case communication
    /// Чат с контактом (2.0-B, пуш «Новое сообщение»: `contact_id` в теле); без контакта — вкладка «Общение».
    case messages
    /// Вкладка «Разговор».
    case conversation
    /// Старые пуши: вкладка «Перевод» снята, ссылка ведёт в «Общение» (AppNavigation).
    case translator
    /// Вкладка «Баланс».
    case balance
    /// Настройки → «Возможности».
    case capabilities
    /// Настройки.
    case settings
    /// Настройки → «Память».
    case memory

    /// Схема ссылок в приложение (`CFBundleURLSchemes` обоих Info.plist) — для событий App Store (07.10).
    static let urlScheme = "inly"

    /// Место по ссылке `inly://<место>` (регистр не важен); чужая схема или неизвестное место — `nil`.
    init?(url: URL) {
        guard url.scheme?.lowercased() == Self.urlScheme, let host = url.host()?.lowercased() else { return nil }
        self.init(rawValue: host)
    }
}
