//
//  AppNotification.swift
//  Inly · Ядро (iOS)
//
//  Что делает: объявляет имена уведомлений, которыми Siri, «Команды» и CarPlay просят приложение начать
//  или закончить разговор.
//  Зачем: интенты App Intents не имеют ссылки на экраны; команда идёт через NotificationCenter, а имя — одна
//  константа для отправителя и получателя.
//  Связи: отправляет AppIntents.swift (StartConversationIntent, StopConversationIntent), принимает экран «Разговор».
//

import Foundation

/// Имена уведомлений команд Siri и «Команд» для NotificationCenter.
extension Notification.Name {
    /// Siri / «Команды» / голос CarPlay: начать разговор, как по кнопке (согласие и баланс проверяются как обычно).
    static let sovaStartConversation = Notification.Name("sovaStartConversation")
    /// Siri / «Команды»: закончить текущий разговор.
    static let sovaStopConversation = Notification.Name("sovaStopConversation")
    /// Siri / «Команды»: позвонить контакту Inly (`object` — id контакта; Ф10 «Общения», 16.10).
    static let sovaCallContact = Notification.Name("sovaCallContact")
    /// iOS выдала токен APNs (`object` — `Data`; из `AppDelegate`, 26.09).
    static let sovaPushToken = Notification.Name("sovaPushToken")
    /// iOS не выдала токен APNs (`object` — `Error`; из `AppDelegate`).
    static let sovaPushTokenFailed = Notification.Name("sovaPushTokenFailed")
}
