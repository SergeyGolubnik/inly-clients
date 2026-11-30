//
//  AppLinks.swift
//  Inly · Ядро (iPhone и часы)
//
//  Что делает: хранит внешние адреса приложения — политику конфиденциальности, условия использования, страницу
//  отзыва в App Store и адрес сервера Inly по умолчанию.
//  Зачем: один источник адресов вместо литералов в экранах; разбор строки в URL — в одном месте с понятной
//  ошибкой вместо разбросанных `URL(string:)!`.
//  Связи: PaywallScreen, ConsentScreen, SettingsScreen (ссылки), AppSettings (адрес сервера по умолчанию).
//

import Foundation

/// Внешние адреса приложения.
enum AppLinks {
    /// Политика конфиденциальности Inly (новый домен с 2.0 — план домена, фаза 4; старый адрес отдаёт ту же страницу).
    static let privacy = url("https://inly.chat/privacy")
    /// Условия использования — стандартное лицензионное соглашение Apple (EULA).
    static let terms = url("https://www.apple.com/legal/internet-services/itunes/dev/stdeula/")
    /// Страница «Написать отзыв» приложения в App Store (приложение 6812529125).
    static let writeReview = url("https://apps.apple.com/app/id6812529125?action=write-review")
    /// Адрес сервера Inly по умолчанию (строка — так он хранится в настройках, см. `AppSettings.backendURLString`);
    /// с 2.0 — только новый домен: прежний обслуживает старые версии и после обновлений будет снят (владелец 12.10).
    static let defaultBackendAddress = "https://inly.chat"

    /// Разбирает адрес, записанный в коде; неверный литерал — ошибка программиста, она всплывёт при первом обращении.
    private static func url(_ string: StaticString) -> URL {
        guard let url = URL(string: "\(string)") else { preconditionFailure("AppLinks: неверный адрес \(string)") }
        return url
    }
}
