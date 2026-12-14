//
//  AppDelegate.swift
//  Inly · Оболочка: вход в приложение
//
//  Что делает: делегат UIKit рядом со SwiftUI — принимает токен APNs (и отказ в нём) и пересылает его уведомлением
//  NotificationCenter сервису пушей.
//  Зачем: пуш-уведомления (владелец 26.09, ADR-0018): токен iOS отдаёт только делегату приложения; уведомление вместо
//  ссылки на контейнер — без нового синглтона (ADR-0009).
//  Связи: GlassesVoiceApp (`@UIApplicationDelegateAdaptor`), PushService (слушает `.sovaPushToken`), AppNotification.
//

import UIKit

/// Делегат приложения: токен APNs.
final class AppDelegate: NSObject, UIApplicationDelegate {
    /// iOS выдала токен APNs (после `registerForRemoteNotifications`).
    func application(_ application: UIApplication, didRegisterForRemoteNotificationsWithDeviceToken deviceToken: Data) {
        NotificationCenter.default.post(name: .sovaPushToken, object: deviceToken)
    }

    /// iOS не выдала токен (нет сети, нет права `aps-environment` в подписи).
    func application(_ application: UIApplication, didFailToRegisterForRemoteNotificationsWithError error: Error) {
        NotificationCenter.default.post(name: .sovaPushTokenFailed, object: error)
    }

    /// Фоновый сигнал канала: завершить только после вызова обработчика.
    func application(_ application: UIApplication, didReceiveRemoteNotification userInfo: [AnyHashable: Any],
                     fetchCompletionHandler completionHandler: @escaping (UIBackgroundFetchResult) -> Void) {
        guard let push = ChannelPush.from(userInfo) else {
            completionHandler(.noData)
            return
        }
        Task { @MainActor in
            await ChannelPushRouter.handler?(push)
            completionHandler(.newData)
        }
    }
}
