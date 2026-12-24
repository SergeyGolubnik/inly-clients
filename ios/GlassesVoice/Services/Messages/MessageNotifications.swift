//
//  MessageNotifications.swift
//  Inly · Сервисы / Сообщения
//
//  Что делает: категория уведомления «Новое сообщение» с действием «Ответить» (поле ввода; на часах — диктовка) и
//  разбор `contact_id` из тела пуша сервера (`inly: { kind: message, contact_id }`).
//  Зачем: 2.0-B, Ф9 — ответ из уведомления на iPhone и Apple Watch без открытия приложения: iPhone шлёт
//  `POST /v1/messages`; сервер ставит категорию в `aps.category` (lib/message-service.mjs).
//  Связи: ActionNotifications (делегат центра уведомлений, регистрирует категорию), MessagesService
//  (`replyFromNotification`), AppContainer.
//

import Foundation
import UserNotifications

/// Уведомления о сообщениях.
enum MessageNotifications {
    /// Категория пуша «Новое сообщение» (то же значение — `MESSAGE_PUSH_CATEGORY` сервера).
    static let categoryID = "inly.message"
    /// Действие «Ответить».
    static let replyActionID = "inly.message.reply"

    /// Категория с действием «Ответить» (текст подписей — на языке интерфейса).
    static var category: UNNotificationCategory {
        // Поле ответа: подпись действия, кнопка и подсказка.
        let reply = UNTextInputNotificationAction(identifier: replyActionID, title: L10n.Push.messageReply, options: [],
                                                  textInputButtonTitle: L10n.Push.messageReplySend,
                                                  textInputPlaceholder: L10n.Push.messageReplyPlaceholder)
        return UNNotificationCategory(identifier: categoryID, actions: [reply], intentIdentifiers: [], options: [])
    }

    /// Пуш о SOS, но не об отбое (C-0117).
    nonisolated static func isSos(_ userInfo: [AnyHashable: Any]) -> Bool {
        (userInfo["inly"] as? [String: Any])?["sos"] as? String == SosMark.Kind.on.rawValue
    }

    /// Пуш о SOS именно этого чата.
    nonisolated static func isSos(_ userInfo: [AnyHashable: Any], of chatID: String) -> Bool {
        isSos(userInfo) && contactID(from: userInfo) == chatID.lowercased()
    }

    /// Чат открыт: уведомления о его SOS больше не нужны, снятие обрывает и сигнал (ERR-0390).
    static func silenceSos(of chatID: String) async {
        let center = UNUserNotificationCenter.current()
        let ids = await center.deliveredNotifications()
            .filter { isSos($0.request.content.userInfo, of: chatID) }
            .map(\.request.identifier)
        if !ids.isEmpty { center.removeDeliveredNotifications(withIdentifiers: ids) }
    }

    /// Контакт пуша «Новое сообщение» (только UUID); nil — не сообщение.
    nonisolated static func contactID(from userInfo: [AnyHashable: Any]) -> String? {
        guard let fields = userInfo["inly"] as? [String: Any], fields["kind"] as? String == "message",
              let id = fields["contact_id"] as? String, UUID(uuidString: id) != nil else { return nil }
        return id.lowercased()
    }
}
