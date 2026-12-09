//
//  PollBallot.swift
//  Inly · Сообщения
//
//  Что делает: голос участника в опросе группы (C-0070) — номера вариантов, время и курсор сервера.
//  Зачем: итог — последний голос участника: порядок по `created_at`, затем `seq`.
//  Связи: ChatPoll.ballots, PollAction; groups.md § «Опросы».
//

import Foundation

/// Голос участника.
struct PollBallot: Codable, Equatable {
    /// Номера вариантов; пусто — голос отозван.
    var choices: [Int]
    /// `created_at` сервера сообщения-голоса.
    var at: Date
    /// Курсор ленты сообщения-голоса — второй ключ порядка.
    var seq: Int

    /// Этот голос новее `other`: по `created_at`, затем по `seq`.
    func newer(than other: PollBallot) -> Bool { at > other.at || (at == other.at && seq > other.seq) }
}
