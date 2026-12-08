//
//  MessageFailure+Display.swift
//  Inly · Экран контакта · Отображение
//
//  Что делает: тексты отказов сообщения: подпись «не отправлено» под пузырём (с причиной) и короткое уведомление
//  изменения, удаления и отправки.
//  Зачем: 2.0-B, Ф9 — сервис отдаёт код, текст выбирает слой отображения (ADR-0009); блок собеседника не называется.
//  Связи: MessageFailure, ChatMessageRow, ContactChatViewModel.
//

import Foundation

/// Тексты отказов сообщения.
extension MessageFailure {
    /// Подпись под неотправленным сообщением.
    var sendText: String {
        switch self {
        case .peerBlocked: return L10n.Chat.failureBlocked
        case .peerOutdated: return L10n.Chat.failureOutdated
        case .peerDeleted: return L10n.Chat.failureDeleted
        case .rejected: return L10n.Chat.failureRejected
        case .tooLong: return L10n.Chat.failureTooLong
        case .tooMany: return L10n.Chat.failureTooMany
        case .messagesOff: return L10n.Chat.failureOff
        case .badDeliverAt: return L10n.Chat.scheduleBadTime
        case .alreadyDelivered: return L10n.Chat.scheduledAlready
        case .server(code: "attachment_too_large", _):
            return L10n.Chat.attachFailureTooLarge(BackendFeatures.fallbackAttachmentMaxBytes / 1_048_576)
        case .server(code: "attachment_type", _): return L10n.Chat.attachFailureType
        case .server(code: "attachment_rejected", _): return L10n.Chat.failureRejected
        case .server(code: "attachments_quota", _): return L10n.Chat.attachFailureQuota
        default: return L10n.Chat.failureRetry
        }
    }

    /// Короткое уведомление над композером (изменение, удаление, отправка).
    var noticeText: String {
        switch self {
        case .rejected: return L10n.Chat.failureRejected
        case .tooLong: return L10n.Chat.failureTooLong
        case .messagesOff: return L10n.Chat.failureOff
        case .badDeliverAt: return L10n.Chat.scheduleBadTime
        case .alreadyDelivered: return L10n.Chat.scheduledAlready
        default: return L10n.Chat.actionFailed
        }
    }
}
