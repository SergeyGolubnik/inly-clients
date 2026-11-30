//
//  E2eContent.swift
//  Inly · Сквозное шифрование
//
//  Что делает: хранит содержимое конверта сообщения — версию формата, текст и ключ вложения.
//  Зачем: шифруется целиком, поэтому текст и ключ файла не видны серверу (C-0049, protocol/e2e.md);
//  поля — как на Android (E2eContent в SealedMessagesBackend.kt).
//  Связи: кодирует и разбирает SealedMessagesBackend; поле вложения — E2eAttachmentKey.
//

import Foundation

/// Содержимое конверта.
struct E2eContent: Codable, Equatable {
    /// Версия формата содержимого.
    var v = 1
    /// Текст сообщения; nil — сообщение без текста (только файл).
    var text: String?
    /// Ключ вложения; nil — вложения нет.
    var attachment: E2eAttachmentKey?

    /// Собирает содержимое из текста и ключа вложения.
    init(text: String? = nil, attachment: E2eAttachmentKey? = nil) {
        self.text = text
        self.attachment = attachment
    }

    /// Разбирает JSON; нет `v` — версия 1 (e2e.md: старые сборки Android не писали поле по умолчанию).
    init(from decoder: Decoder) throws {
        let box = try decoder.container(keyedBy: CodingKeys.self)
        v = try box.decodeIfPresent(Int.self, forKey: .v) ?? 1
        text = try box.decodeIfPresent(String.self, forKey: .text)
        attachment = try box.decodeIfPresent(E2eAttachmentKey.self, forKey: .attachment)
    }
}
