//
//  PushEnvironment.swift
//  Inly · Пуш-уведомления
//
//  Что делает: окружение APNs этой сборки — sandbox (сборки Xcode, симулятор) или production (TestFlight, App Store):
//  по `aps-environment` в профиле подписи внутри пакета; профиля нет — сборка магазина.
//  Зачем: пуш-уведомления (владелец 26.09, ADR-0018): токен одного окружения другое не примет (BadDeviceToken); сервер
//  при ошибке пробует и второе, но правильная подсказка экономит запрос.
//  Связи: PushProfile, PushService; PushServiceTests (разбор профиля).
//

import Foundation

/// Окружение APNs.
enum PushEnvironment: String {
    /// Песочница: сборки Xcode и симулятор.
    case sandbox
    /// Боевое: TestFlight и App Store.
    case production

    /// Окружение этой сборки.
    static func current(bundle: Bundle = .main) -> PushEnvironment {
        #if targetEnvironment(simulator)
        return .sandbox
        #else
        guard let url = bundle.url(forResource: "embedded", withExtension: "mobileprovision"),
              let data = try? Data(contentsOf: url) else { return .production }
        return parse(provision: data)
        #endif
    }

    /// Окружение по содержимому профиля подписи (plist внутри CMS читается как текст).
    static func parse(provision data: Data) -> PushEnvironment {
        // Текст профиля (двоичные байты подписи заменяются, plist остаётся читаемым).
        let text = String(decoding: data, as: UTF8.self)
        guard let key = text.range(of: "<key>aps-environment</key>") else { return .production }
        return text[key.upperBound...].prefix(80).contains("development") ? .sandbox : .production
    }
}
