//
//  PushNotificationDelegate.swift
//  Inly · Сервисы / Пуши
//
//  Что делает: делегат центра уведомлений iOS — регистрирует категорию «Новое сообщение» с действием «Ответить»,
//  решает, показывать ли баннер при открытом чате, и разбирает касание пуша (какой чат открыть) и ответ из
//  уведомления (отправка без открытия приложения).
//  Зачем: Inly без ИИ (ADR-025) — уведомления нужны только сообщениям и звонкам; один делегат вместо прежнего набора
//  действий ассистента.
//  Связи: MessageNotifications, MessagesService (`replyFromNotification`), AppNavigation, PushService, AppContainer.
//

import UIKit
import UserNotifications

/// Делегат центра уведомлений.
@MainActor
final class PushNotificationDelegate: NSObject, UNUserNotificationCenterDelegate {
    /// Уведомление пришло при открытом приложении: `true` — показать баннер.
    var shouldPresent: ([AnyHashable: Any]) -> Bool = { _ in true }
    /// Лента обновилась (пуш о новом сообщении).
    var onMessage: (() -> Void)?
    /// Касание уведомления: id контакта или ключ чата группы.
    var onOpenChat: ((String) -> Void)?
    /// Ответ из уведомления: id контакта, текст, готово.
    var onReply: ((String, String, @escaping () -> Void) -> Void)?

    /// Регистрирует категорию и становится делегатом центра (один раз).
    func configure() {
        let center = UNUserNotificationCenter.current()
        center.delegate = self
        center.setNotificationCategories([MessageNotifications.category, CalendarNotices.category])
    }

    /// Уведомление пришло, приложение открыто.
    nonisolated func userNotificationCenter(_ center: UNUserNotificationCenter, willPresent notification: UNNotification,
                                           withCompletionHandler completionHandler: @escaping (UNNotificationPresentationOptions) -> Void) {
        // Тело пуша.
        let userInfo = notification.request.content.userInfo
        MainActor.assumeIsolated {
            guard shouldPresent(userInfo) else {
                completionHandler([])
                return
            }
            completionHandler([.banner, .sound, .badge])
        }
    }

    /// Обычное касание открывает группу. Вход в звонок и повторный набор требуют отдельного нажатия в чате.
    func handleGroupTap(_ userInfo: [AnyHashable: Any], action: String) {
        guard action == UNNotificationDefaultActionIdentifier,
              let fields = userInfo["inly"] as? [String: Any],
              let kind = fields["kind"] as? String,
              ["group_message", "group_call", "group_call_missed", CalendarNotices.kind].contains(kind),
              let groupID = fields["group_id"] as? String, UUID(uuidString: groupID) != nil else { return }
        onMessage?()
        onOpenChat?(GroupChat.key(groupID))
    }

    /// Касание уведомления или ответ из него.
    nonisolated func userNotificationCenter(_ center: UNUserNotificationCenter, didReceive response: UNNotificationResponse,
                                            withCompletionHandler completionHandler: @escaping () -> Void) {
        // Тело пуша и действие.
        let userInfo = response.notification.request.content.userInfo
        let action = response.actionIdentifier
        MainActor.assumeIsolated {
            if let contactID = MessageNotifications.contactID(from: userInfo) {
                onMessage?()
                if action == MessageNotifications.replyActionID, let text = (response as? UNTextInputNotificationResponse)?.userText,
                   let reply = onReply {
                    reply(contactID, text, completionHandler)
                    return
                }
                onOpenChat?(contactID)
            } else {
                handleGroupTap(userInfo, action: action)
            }
            completionHandler()
        }
    }
}
