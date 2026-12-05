//
//  GroupReport.swift
//  Inly · Группы
//
//  Что делает: жалоба для владельца и админов с расшифрованной копией текста.
//  Зачем: жалобы разбирают роли группы, сервер содержимого не видит (ADR-024).
//  Связи: GroupsService.reports/resolve.
//

import Foundation
import Observation

/// Жалоба для админа.
struct GroupReport: Equatable, Identifiable {
    /// id жалобы.
    let id: String
    /// Сообщение.
    let messageID: String
    /// Автор сообщения.
    let senderMemberID: String?
    /// Кто пожаловался.
    let reporterMemberID: String
    /// Причина: `spam`, `abuse` или `other`.
    let reason: String
    /// Копия текста (расшифрована); nil — не расшифровалась.
    let text: String?
}
