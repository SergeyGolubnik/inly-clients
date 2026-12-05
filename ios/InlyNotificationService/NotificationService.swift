//
//  NotificationService.swift
//  Inly iOS · расширение уведомлений (C-0038)
//
//  Что делает: пуш «Новое сообщение» (`mutable-content: 1`, `inly.contact_id`) получает заголовок — имя собеседника
//  с этого телефона, как в WhatsApp. Текст остаётся «Новое сообщение» (текста в пуше нет, ADR-016).
//  Связи: NotificationNames (имя), сервер `MessageService.alert` (push.md § 1).
//

import UserNotifications

/// Подставляет имя контакта в заголовок пуша сообщения.
final class NotificationService: UNNotificationServiceExtension {
    private var handler: ((UNNotificationContent) -> Void)?
    private var content: UNMutableNotificationContent?

    override func didReceive(_ request: UNNotificationRequest,
                             withContentHandler contentHandler: @escaping (UNNotificationContent) -> Void) {
        handler = contentHandler
        guard let content = request.content.mutableCopy() as? UNMutableNotificationContent else {
            contentHandler(request.content)
            return
        }
        self.content = content
        let inly = content.userInfo["inly"] as? [String: Any]
        if let contactID = inly?["contact_id"] as? String, !contactID.isEmpty,
           let name = NotificationNames.name(contactID: contactID) {
            content.title = name
        }
        // Упоминание в группе (C-0052, ADR-072): свой текст вместо «Новое сообщение»; строки нет в сборке — как было.
        if (inly?["mention"] as? Int) == 1 || (inly?["mention"] as? Bool) == true {
            // Строки — в бандле приложения (расширение лежит в его PlugIns), затем в своём.
            let app = Bundle(url: Bundle.main.bundleURL.deletingLastPathComponent().deletingLastPathComponent())
            let text = [app, Bundle.main].compactMap { $0?.localizedString(forKey: "push.mention.new", value: nil, table: nil) }
                .first { $0 != "push.mention.new" }
            if let text { content.body = text }
        }
        contentHandler(content)
    }

    /// Время вышло — показываем то, что есть.
    override func serviceExtensionTimeWillExpire() {
        if let handler, let content { handler(content) }
    }
}
