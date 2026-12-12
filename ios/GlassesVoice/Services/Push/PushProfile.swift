//
//  PushProfile.swift
//  Inly · Пуш-уведомления
//
//  Что делает: профиль устройства для сервера пушей — токен APNs, окружение, разрешение iOS, согласие на советы и
//  новости с версией текста, системные языки, регион, часовой пояс, версия приложения; тело запроса и отпечаток.
//  Зачем: пуш-уведомления (владелец 26.09, ADR-0018): цепочка по дням установки и рассылки идут на системном языке
//  устройства и в его дневное время; отпечаток не даёт слать одно и то же при каждом открытии приложения.
//  Связи: PushService (собирает и отправляет), PushEnvironment, LogReporter.appInfo (версия, сборка, вариант);
//  PushServiceTests.
//

import Foundation

/// Профиль устройства для пушей.
struct PushProfile: Equatable {
    /// Токен APNs в hex (nil — iOS ещё не выдала).
    let token: String?
    /// Окружение APNs сборки.
    let environment: PushEnvironment
    /// iOS разрешает показывать уведомления (в том числе «тихо»).
    let authorized: Bool
    /// Согласие на советы и новости Inly.
    let marketing: Bool
    /// Версия текста согласия (nil — не соглашался).
    let consentVersion: Int?
    /// Системные языки устройства по порядку (первый — язык системы).
    let languages: [String]
    /// Регион устройства (ISO 3166-1 alpha-2).
    let region: String?
    /// Часовой пояс IANA.
    let timeZone: String
    /// Версия, сборка, вариант, ОС и модель приложения (как в журнале).
    let app: [String: String]
    /// VoIP-токен PushKit в hex для звонков «Общения» (nil — нет согласия v4, CallKit выключен или токена ещё нет:
    /// уходит `null`, сервер забывает прежний и звонит обычным пушем). Фаза 5.
    var voipToken: String? = nil

    /// Что умеет сборка (`caps`, C-0071): звон группового звонка — только тем, кто его поймёт (VoIP-пуш группы).
    static let caps = ["group_call"]

    /// Тело `POST /v1/push/register`.
    var body: [String: Any] {
        // Поля профиля.
        var fields: [String: Any] = [
            "platform": "ios", "environment": environment.rawValue, "authorized": authorized, "marketing": marketing,
            "languages": Array(languages.prefix(5)), "timezone": timeZone, "app": app,
        ]
        if let token { fields["token"] = token }
        if let consentVersion { fields["consent_version"] = consentVersion }
        if let language = languages.first { fields["language"] = language }
        if let region { fields["region"] = region }
        fields["voip_token"] = voipToken ?? NSNull()
        fields["caps"] = Self.caps
        return fields
    }

    /// Отпечаток профиля: меняется, когда меняется хоть одно поле.
    var fingerprint: String {
        [token ?? "-", environment.rawValue, authorized ? "1" : "0", marketing ? "1" : "0", consentVersion.map(String.init) ?? "-",
         languages.prefix(5).joined(separator: ","), region ?? "-", timeZone,
         app.sorted { $0.key < $1.key }.map { "\($0.key)=\($0.value)" }.joined(separator: "&"), voipToken ?? "-", Self.caps.joined(separator: ",")].joined(separator: "|")
    }

    /// Токен APNs в hex (как его ждёт сервер).
    static func hex(_ token: Data) -> String {
        token.map { String(format: "%02x", $0) }.joined()
    }
}
