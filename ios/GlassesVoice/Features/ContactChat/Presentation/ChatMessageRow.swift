//
//  ChatMessageRow.swift
//  Inly · Экран контакта · Отображение
//
//  Что делает: сообщение ленты, готовое для `InlyMessageBubble` и меню долгого нажатия: текст, время и «изменено»,
//  галочки с подписью VoiceOver, «Переслано», цитата ответа, реакции, подпись ошибки; что можно сделать (ответить,
//  копировать, изменить, удалить у всех, повторить).
//  Зачем: 2.0-B, Ф9 — форматирование и правила «что можно» — не во вью (ADR-0009), проверяются тестом.
//  Связи: ChatMessage, MessageFailure+Display, ChatTimelineBuilder, ContactChatScreen, ChatMessageView.
//

import Foundation

/// Сообщение ленты для показа.
struct ChatMessageRow: Identifiable, Equatable {
    /// Id сообщения (до ответа сервера — `client_id`).
    let id: String
    /// Своё.
    let isMine: Bool
    /// Текст в пузыре.
    let text: String
    /// Время · «изменено».
    let meta: String
    /// Символ галочек своего; nil — чужое.
    var statusSymbol: String?
    /// Галочки акцентом («прочитано»).
    let statusHighlighted: Bool
    /// Подпись VoiceOver галочек.
    var statusLabel: String?
    /// «Переслано».
    let header: String?
    /// Цитата: кому отвечали.
    let quoteTitle: String?
    /// Цитата: начало текста.
    let quoteText: String?
    /// Id сообщения, на которое ответили (касание цитаты — к нему); nil — не ответ.
    let replyToID: String?
    /// Подсвечено (переход из цитаты или закрепа) — в данных строки, чтобы ленивая лента её перерисовала (15.10).
    var highlighted = false
    /// Закреплено (пункт меню «Открепить»).
    var isPinned = false
    /// Хвостик пузыря: первое сообщение подряд с этой стороны (ChatTimelineBuilder, 16.10).
    var showsTail = true
    /// Реакции (моя и собеседника).
    let reaction: String?
    /// Подпись под пузырём (ошибка, «Переведено — коснитесь…»).
    var footnote: String?
    /// Подпись — ошибка.
    var footnoteIsError: Bool
    /// Удалено у всех (приглушённый вид).
    let isDeleted: Bool
    /// Справа налево (ar/he).
    let rightToLeft: Bool
    /// Текст для «Копировать» (то, что видно).
    let copyText: String?
    /// Можно ответить с цитатой.
    var canReply: Bool
    /// Можно изменить (своё отправленное).
    var canEdit: Bool
    /// Можно удалить у всех (своё отправленное).
    var canDeleteForEveryone: Bool
    /// Можно повторить отправку.
    var canRetry: Bool
    /// Можно поставить реакцию и переслать.
    var canReact: Bool
    /// Вложение для пузыря (Ф9b); миниатюру и проигрывание добавляет модель экрана.
    var attachment: InlyAttachmentModel?
    /// Файл вложения на телефоне (миниатюра, просмотр); nil — нет.
    let attachmentFile: String?
    /// Вид вложения.
    let attachmentKind: ChatAttachment.Kind?

    /// Строка по сообщению: `peerName` — имя собеседника для цитаты, `replied` — сообщение, на которое ответили.
    init(message: ChatMessage, peerName: String, replied: ChatMessage?) {
        id = message.id
        isMine = message.outgoing
        isDeleted = message.deleted
        // Текст: удалено или сам текст.
        let shown = message.displayText
        text = message.deleted ? L10n.Chat.messageDeleted : (shown ?? "")
        // Время и «изменено».
        let time = message.createdAt.formatted(date: .omitted, time: .shortened)
        meta = message.editedAt != nil && !message.deleted ? L10n.Chat.messageMetaEdited(time) : time
        header = message.forwarded && !message.deleted ? L10n.Chat.messageForwarded : nil
        // Цитата ответа.
        if let replied, !message.deleted {
            quoteTitle = replied.outgoing ? L10n.Chat.you : peerName
            quoteText = replied.deleted ? L10n.Chat.messageDeleted : (replied.displayText.map(Self.snippet) ?? replied.attachment?.kindTitle)
            replyToID = replied.id
        } else {
            quoteTitle = nil
            quoteText = nil
            replyToID = nil
        }
        reaction = [message.reactionPeer, message.reactionMine].compactMap { $0 }.joined()
            .nilIfEmpty
        // Направление письма — по самому тексту (правило Unicode P2): языка сообщения сервер не отдаёт (ADR-025).
        rightToLeft = ScriptDirection.isRightToLeft(shown ?? "")
        copyText = message.deleted ? nil : shown
        // Состояние своего.
        let status = message.outgoing ? ChatMessageRow.status(of: message) : nil
        statusSymbol = status?.symbol
        statusHighlighted = status?.highlighted ?? false
        statusLabel = status?.label
        if message.outgoing, message.delivery == .failed {
            footnote = MessageFailure.from(status: 0, code: message.failureCode).sendText
            footnoteIsError = true
        } else {
            footnote = nil
            footnoteIsError = false
        }
        attachment = message.deleted ? nil : message.attachment?.model
        attachmentFile = message.deleted ? nil : message.attachment?.localFile
        attachmentKind = message.deleted ? nil : message.attachment?.kind
        let sent = message.delivery == .sent && !message.deleted
        canReply = sent
        canReact = sent
        canEdit = message.outgoing && sent && (message.text != nil || message.attachment == nil)
        canDeleteForEveryone = message.outgoing && sent
        canRetry = message.outgoing && message.delivery == .failed && MessageFailure.from(status: 0, code: message.failureCode).isRetryable
    }

    /// Начало текста для цитаты и превью: одна строка, не длиннее `MessagesTuning.quoteLength`.
    static func snippet(_ text: String) -> String {
        let line = text.replacingOccurrences(of: "\n", with: " ")
        guard line.count > MessagesTuning.quoteLength else { return line }
        return String(line.prefix(MessagesTuning.quoteLength)) + "…"
    }

    /// Галочки своего: символ, акцент, подпись VoiceOver.
    static func status(of message: ChatMessage) -> (symbol: String, highlighted: Bool, label: String) {
        switch message.delivery {
        case .sending: return (InlySymbol.messageSending, false, L10n.Chat.statusSending)
        case .failed: return (InlySymbol.errorCircle, false, L10n.Chat.statusFailed)
        case .sent:
            if message.readAt != nil { return (InlySymbol.messageRead, true, L10n.Chat.statusRead) }
            if message.deliveredAt != nil { return (InlySymbol.messageDelivered, false, L10n.Chat.statusDelivered) }
            return (InlySymbol.messageSent, false, L10n.Chat.statusSent)
        }
    }
}

/// Пустая строка как nil.
private extension String {
    /// nil вместо пустой строки.
    var nilIfEmpty: String? { isEmpty ? nil : self }
}
