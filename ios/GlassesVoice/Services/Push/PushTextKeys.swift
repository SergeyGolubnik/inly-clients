//
//  PushTextKeys.swift
//  Inly · Пуш-уведомления
//
//  Что делает: перечисляет ключи текстов пушей, которые сервер шлёт `loc-key` (backend/lib/call-push.mjs
//  `CALL_PUSH_KEYS`, lib/message-service.mjs `MESSAGE_PUSH_KEY`), — iOS переводит их по Localizable.strings приложения.
//  Зачем: ERR-0207 (12.10, два iPhone) — ключей звонковых пушей не было в строках, пуш показывал «push.call.missed»;
//  список держит ключи «используемыми» для `l10n-check` и проверяется тестом на всех языках.
//  Связи: backend/lib/call-push.mjs, Shared/Resources/Localization/*/Localizable.strings, PushTextKeysTests.
//

import Foundation

/// Ключи текстов серверных пушей (`loc-key`).
enum PushTextKeys {
    /// Звонковые пуши сервера: входящий без CallKit, пропущенный, собеседник открыл ссылку, снова на связи.
    static let call = ["push.call.incoming", "push.call.missed", "push.call.linkOpened", "push.call.peerBack",
                       "push.group_call.incoming", "push.group_call.missed"]
    /// Пуш «Новое сообщение» (2.0-B, backend/lib/message-service.mjs `MESSAGE_PUSH_KEY`): без имени и текста.
    static let message = ["push.message.new"]
    /// Все ключи серверных пушей.
    static var all: [String] { call + message }
}
