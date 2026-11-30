//
//  CallChatRow.swift
//  Inly · Звонок · Отображение
//
//  Что делает: реплика чата с гостем, готовая для `InlyMessageBubble`: текст, время, галочка или ошибка своей.
//  Зачем: 2.0-B, Ф9 (вопрос 11a) — тексты и правила показа — не во вью (ADR-0009).
//  Связи: CallChatLine, CallChatViewModel, CallChatSheet.
//

import Foundation

/// Реплика чата с гостем для показа.
struct CallChatRow: Identifiable, Equatable {
    /// Id реплики.
    let id: String
    /// Моя.
    let isMine: Bool
    /// Текст в пузыре.
    let text: String
    /// Время.
    let meta: String
    /// Галочка своей; nil — чужая.
    let statusSymbol: String?
    /// Подпись под пузырём (ошибка).
    let footnote: String?
    /// Подпись — ошибка.
    let footnoteIsError: Bool

    /// Строка по реплике.
    init(line: CallChatLine) {
        id = line.id
        isMine = line.mine
        text = line.text
        meta = line.at.formatted(date: .omitted, time: .shortened)
        switch line.state {
        case .sending:
            statusSymbol = InlySymbol.messageSending
            footnote = nil
            footnoteIsError = false
        case .sent:
            statusSymbol = line.mine ? InlySymbol.messageSent : nil
            footnote = nil
            footnoteIsError = false
        case .failed(let code):
            statusSymbol = InlySymbol.errorCircle
            footnote = Self.failureText(code)
            footnoteIsError = true
        }
    }

    /// Текст отказа реле по коду.
    static func failureText(_ code: String) -> String {
        switch code {
        case "peer_offline": return L10n.Call.chatPeerOffline
        case "chat_unavailable": return L10n.Call.chatUnavailable
        case "message_rejected": return L10n.Chat.failureRejected
        case "message_too_long": return L10n.Chat.failureTooLong
        case "too_many_messages": return L10n.Chat.failureTooMany
        case "messages_off": return L10n.Chat.failureOff
        default: return L10n.Call.chatNotSent
        }
    }
}
