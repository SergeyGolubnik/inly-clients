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
            let text = localized("push.mention.new")
            if let text { content.body = text }
        }
        // SOS и отбой близкого (C-0117): свой текст, звук и важность уже задал сервер.
        if let kind = inly?["sos"] as? String, kind == "on" || kind == "off", let text = localized("push.sos.\(kind)") {
            content.body = text
        }
        contentHandler(content)
    }

    /// Строка по ключу: из бандла приложения (расширение лежит в его PlugIns), затем из своего; nil — строки нет.
    private func localized(_ key: String) -> String? {
        let app = Bundle(url: Bundle.main.bundleURL.deletingLastPathComponent().deletingLastPathComponent())
        return [app, Bundle.main].compactMap { $0?.localizedString(forKey: key, value: nil, table: nil) }.first { $0 != key }
    }

    /// Время вышло — показываем то, что есть.
    override func serviceExtensionTimeWillExpire() {
        if let handler, let content { handler(content) }
    }
}
