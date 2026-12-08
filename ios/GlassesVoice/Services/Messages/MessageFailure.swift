//
//  MessageFailure.swift
//  Inly · Сервисы / Сообщения
//
//  Что делает: отказ сообщения по стабильному `code` сервера (backend/API.md «Сообщения»): блок, собеседнику нужно
//  обновить приложение, контакт удалил данные, модерация, длина, частота, нет денег, сбой сервера; сеть.
//  Зачем: 2.0-B, Ф9 — экран чата выбирает свой текст по коду (ADR-0009: тексты — в `+Display`, не в сервисе).
//  Связи: BackendSessionClient+Messages, MessagesService, MessageFailure+Display.
//

import Foundation

/// Отказ сообщения.
enum MessageFailure: Error, Equatable {
    /// Сообщения выключены на сервере (`messages_off`).
    case messagesOff
    /// Денег нет (`balance_empty`).
    case balanceEmpty
    /// Я заблокировал собеседника (`peer_blocked`).
    case peerBlocked
    /// Собеседнику нужно обновить Inly (`peer_outdated`).
    case peerOutdated
    /// Собеседник удалил свои данные (`peer_deleted`).
    case peerDeleted
    /// Модерация не пропустила (`message_rejected`).
    case rejected
    /// Слишком длинное (`message_too_long`).
    case tooLong
    /// Слишком много сообщений подряд (`too_many_messages`).
    case tooMany
    /// Сбой на стороне сервера (`upstream`).
    case upstream
    /// Сообщение или контакт не найдены (`not_found`).
    case notFound
    /// Время отложенного вне окна «от минуты до 30 дней» (`bad_deliver_at`, C-0069).
    case badDeliverAt
    /// Отложенное уже отправлено (`already_delivered`, C-0069).
    case alreadyDelivered
    /// Сервер не настроен (режим без сервера).
    case notConfigured
    /// Нет сети; текст — для журнала.
    case network(String)
    /// Другой отказ: код и статус.
    case server(code: String, status: Int)

    /// Отказ по ответу сервера.
    static func from(status: Int, code: String?) -> MessageFailure {
        switch code {
        case "messages_off": return .messagesOff
        case "balance_empty", "balance_low": return .balanceEmpty
        case "peer_blocked": return .peerBlocked
        case "peer_outdated": return .peerOutdated
        case "peer_deleted": return .peerDeleted
        case "message_rejected": return .rejected
        case "message_too_long": return .tooLong
        case "too_many_messages", "rate_limited": return .tooMany
        case "upstream": return .upstream
        case "not_found": return .notFound
        case "bad_deliver_at": return .badDeliverAt
        case "already_delivered": return .alreadyDelivered
        default: return .server(code: code ?? "http_\(status)", status: status)
        }
    }

    /// Любая ошибка как отказ сообщения (сеть звонков и «не настроено» — свои случаи).
    init(_ error: Error) {
        switch error {
        case let failure as MessageFailure: self = failure
        case CallFailure.notConfigured: self = .notConfigured
        case CallFailure.network(let text): self = .network(text)
        case CallFailure.server(let code, let status): self = Self.from(status: status, code: code)
        default: self = .network(error.localizedDescription)
        }
    }

    /// Стабильный код для журнала и сохранения в сообщении.
    var code: String {
        switch self {
        case .messagesOff: return "messages_off"
        case .balanceEmpty: return "balance_empty"
        case .peerBlocked: return "peer_blocked"
        case .peerOutdated: return "peer_outdated"
        case .peerDeleted: return "peer_deleted"
        case .rejected: return "message_rejected"
        case .tooLong: return "message_too_long"
        case .tooMany: return "too_many_messages"
        case .upstream: return "upstream"
        case .notFound: return "not_found"
        case .badDeliverAt: return "bad_deliver_at"
        case .alreadyDelivered: return "already_delivered"
        case .notConfigured: return "not_configured"
        case .network: return "network"
        case .server(let code, _): return code
        }
    }

    /// Повтор той же отправки может пройти (сеть, частота, сбой сервера) — в отличие от блока или модерации.
    var isRetryable: Bool {
        switch self {
        // Вложение больше предела, не того типа или отклонено модерацией — повтор не поможет (Ф9b).
        case .server(code: "attachment_too_large", _), .server(code: "attachment_type", _), .server(code: "attachment_rejected", _):
            return false
        case .network, .tooMany, .upstream, .server, .messagesOff: return true
        default: return false
        }
    }
}
