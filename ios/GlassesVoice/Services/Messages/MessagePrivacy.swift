//
//  MessagePrivacy.swift
//  Inly · Сервисы / Сообщения
//
//  Что делает: настройки конфиденциальности сообщений с сервера — отчёты о прочтении и «был(а) в сети»
//  (`GET|PATCH /v1/messages/settings`, backend/API.md «Сообщения»).
//  Зачем: 2.0-B, Ф9c — как в WhatsApp: обе настройки взаимные (выключил — не видишь и у других; вопрос 26, 12.10).
//  Связи: MessagesBackendProviding, MessagesService, CommunicationPrivacyViewModel.
//

import Foundation

/// Конфиденциальность сообщений.
struct MessagePrivacy: Equatable {
    /// Отчёты о прочтении (синие галочки).
    var readReceipts: Bool
    /// «В сети» и «был(а) …».
    var lastSeen: Bool

    /// Готовые значения (тесты, превью, заглушка).
    init(readReceipts: Bool = true, lastSeen: Bool = true) {
        self.readReceipts = readReceipts
        self.lastSeen = lastSeen
    }

    /// Разбор `{settings: {read_receipts, last_seen}}`; без `settings` — nil.
    init?(json object: [String: Any]) {
        guard let settings = object["settings"] as? [String: Any] else { return nil }
        readReceipts = settings["read_receipts"] as? Bool ?? true
        lastSeen = settings["last_seen"] as? Bool ?? true
    }
}
