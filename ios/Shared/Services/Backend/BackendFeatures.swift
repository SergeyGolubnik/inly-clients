//
//  BackendFeatures.swift
//  Inly · Сервер (iPhone)
//
//  Что делает: флаги возможностей из подписанного `GET /v1/config` (C-0010) — звонки, CallKit, сообщения, вложения,
//  видеозвонки — и их пределы (длина сообщения, размер файла); запасные значения на случай, если сервер их не прислал.
//  Зачем: доступность чата и вложений живёт на сервере (правило #8 CLAUDE.md); в приложении — только чтение флагов.
//  Связи: ClientConfig, ServerFeatures, BackendSessionClient.features() (DEBUG, свой сервер), экраны «Общения» и чата.
//

#if !os(watchOS)
import Foundation

/// Возможности сервера.
struct BackendFeatures: Equatable {
    /// Звонки «Общения» включены на сервере (`features.calls`); старый сервер — выключены.
    var callsAvailable = false
    /// Звонки через CallKit и VoIP-пуши (`features.callkit`); старый сервер — нет.
    var callKitAvailable = false
    /// Сообщения включены на сервере (`features.messages`); старый сервер — выключены.
    var messagesAvailable = false
    /// Предел длины сообщения (знаков).
    var messageMaxChars = BackendFeatures.fallbackMessageMaxChars
    /// Вложения в сообщениях (`features.attachments`); старый сервер — нет.
    var attachmentsAvailable = false
    /// Предел файла вложения (байт).
    var attachmentMaxBytes = BackendFeatures.fallbackAttachmentMaxBytes
    /// Видеозвонки (`features.video`); старый сервер — нет.
    var videoCallsAvailable = false

    /// Запасной предел длины сообщения (знаков; источник правды — `MESSAGE_MAX_CHARS` сервера).
    static let fallbackMessageMaxChars = 2000
    /// Запасной предел файла вложения (25 МБ; источник правды — `ATTACHMENT_MAX_MB` сервера).
    static let fallbackAttachmentMaxBytes = 25 * 1024 * 1024

    /// Разбор payload `GET /v1/config` словарём; нет поля — выключено.
    init(json object: [String: Any]) {
        // Флаги возможностей и пределы.
        let features = object["features"] as? [String: Any] ?? [:]
        let limits = object["limits"] as? [String: Any] ?? [:]
        callsAvailable = features["calls"] as? Bool ?? false
        callKitAvailable = features["callkit"] as? Bool ?? false
        messagesAvailable = features["messages"] as? Bool ?? false
        attachmentsAvailable = features["attachments"] as? Bool ?? false
        videoCallsAvailable = features["video"] as? Bool ?? false
        messageMaxChars = limits["message_max_chars"] as? Int ?? BackendFeatures.fallbackMessageMaxChars
        attachmentMaxBytes = limits["attachment_max_bytes"] as? Int ?? BackendFeatures.fallbackAttachmentMaxBytes
    }

    /// Флаги проверенного конфига.
    init(config: ClientConfig) {
        callsAvailable = config.features.calls
        callKitAvailable = config.features.callkit
        messagesAvailable = config.features.messages
        attachmentsAvailable = config.features.attachments
        videoCallsAvailable = config.features.video
        messageMaxChars = config.limits.messageMaxChars
        attachmentMaxBytes = config.limits.attachmentMaxBytes
    }

    /// Пустой набор (сервер не ответил): без сети и до первого ответа.
    init() {}
}
#endif
