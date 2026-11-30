//
//  CallNotices.swift
//  Inly · Сервисы / Звонки
//
//  Что делает: локальное уведомление «Пропущенный звонок в Inly — разрешите микрофон в Настройках → Inly, чтобы
//  отвечать на звонки», когда входящий принят (системный экран, часы, машина) без доступа к микрофону.
//  Зачем: план «Общение», фаза 5 (сценарий 7, чек-лист «Звонки» п. 19): на заблокированном iPhone запрос доступа не
//  показать — звонок завершается, а человек узнаёт почему.
//  Связи: CallEngine (`notifyMicrophoneDenied`, ставит AppContainer), UNUserNotificationCenter, L10n.Call.
//

import UserNotifications

/// Уведомления звонков.
enum CallNotices {
    /// «Разрешите микрофон…» после неотвеченного из-за доступа входящего.
    static func microphoneDenied() {
        // Текст уведомления.
        let content = UNMutableNotificationContent()
        content.title = L10n.Call.micDeniedTitle
        content.body = L10n.Call.micDeniedAnswer
        content.sound = .default
        UNUserNotificationCenter.current().add(UNNotificationRequest(identifier: "call.microphoneDenied", content: content, trigger: nil))
    }
}
