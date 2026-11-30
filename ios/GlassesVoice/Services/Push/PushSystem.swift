//
//  PushSystem.swift
//  Inly · Пуш-уведомления
//
//  Что делает: системные вызовы пушей одним набором — состояние разрешения iOS, системный запрос разрешения,
//  регистрация в APNs, настройки устройства (языки, регион, часовой пояс), текущее время.
//  Зачем: пуш-уведомления (владелец 26.09, ADR-0018); тесты `PushService` подменяют набор и не трогают iOS.
//  Связи: PushService, UNUserNotificationCenter, UIApplication, PermissionState.
//

import UIKit
import UserNotifications

/// Системные вызовы пушей.
struct PushSystem {
    /// Состояние разрешения на уведомления.
    var permission: () async -> PermissionState
    /// Системный запрос разрешения (баннер, звук, значок); true — разрешено.
    var requestPermission: () async -> Bool
    /// Регистрация в APNs (токен придёт в `AppDelegate`).
    var registerForRemote: () -> Void
    /// Системные языки по порядку.
    var languages: () -> [String]
    /// Регион устройства.
    var region: () -> String?
    /// Часовой пояс IANA.
    var timeZone: () -> String
    /// Текущее время.
    var now: () -> Date

    /// Настоящая iOS.
    @MainActor static let live = PushSystem(
        permission: {
            switch await UNUserNotificationCenter.current().notificationSettings().authorizationStatus {
            case .authorized, .ephemeral: return .granted
            case .provisional: return .limited
            case .notDetermined: return .notDetermined
            case .denied: return .denied
            @unknown default: return .denied
            }
        },
        requestPermission: { (try? await UNUserNotificationCenter.current().requestAuthorization(options: [.alert, .sound, .badge])) ?? false },
        registerForRemote: { UIApplication.shared.registerForRemoteNotifications() },
        languages: { Locale.preferredLanguages },
        region: { Locale.current.region?.identifier },
        timeZone: { TimeZone.current.identifier },
        now: Date.init
    )
}
