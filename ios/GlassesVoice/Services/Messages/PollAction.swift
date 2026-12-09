//
//  PollAction.swift
//  Inly · Сообщения
//
//  Что делает: голос или закрытие опроса из ленты (сервисное `vote`/`poll_close`, C-0070).
//  Зачем: такие записи не идут в ленту — MessagesStore применяет их к опросу.
//  Связи: SealedMessagesBackend (разбор), MessagesStore.applyPolls.
//

import Foundation

/// Голос или закрытие опроса из ленты (сервисное `svc: "vote"` / `"poll_close"`).
struct PollAction: Equatable {
    /// id опроса.
    let pollID: String
    /// Кто голосует (отправитель сообщения-голоса).
    let memberID: String
    /// Голос; nil — закрытие.
    let ballot: PollBallot?
}
