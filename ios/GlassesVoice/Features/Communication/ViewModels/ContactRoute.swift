//
//  ContactRoute.swift
//  Inly · Общение · Модель
//
//  Что делает: переход из списка чатов на экран контакта (значение для `NavigationStack(path:)`).
//  Зачем: экран контакта открывается push-переходом, как в мессенджерах (владелец 12.10); путь хранит модель вкладки —
//  переход проверяется тестом без вью.
//  Связи: CommunicationViewModel (`path`), CommunicationScreen (`navigationDestination`), ContactChatScreen.
//

import Foundation

/// Переход на экран контакта.
struct ContactRoute: Hashable {
    /// Id контакта.
    let contactID: String
}
