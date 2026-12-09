//
//  PollContent.swift
//  Inly · Сообщения
//
//  Что делает: опрос в шифрованном содержимом: `{q, o, multi, anon}` (C-0070, ADR-077).
//  Зачем: содержимое несёт только вопрос и варианты; голоса копит каждое устройство.
//  Связи: E2eContent.poll, ChatPoll; groups.md § «Опросы».
//

import Foundation

/// Опрос в шифрованном содержимом: `{q, o, multi, anon}`.
struct PollContent: Codable, Equatable {
    /// Вопрос.
    var q: String
    /// Варианты.
    var o: [String]
    /// Можно несколько.
    var multi = false
    /// Анонимный.
    var anon = false

    /// Содержимое по опросу.
    init(_ poll: ChatPoll) {
        q = poll.question
        o = poll.options
        multi = poll.multi
        anon = poll.anon
    }

    /// Разбирает JSON; нет `multi`/`anon` — `false`.
    init(from decoder: Decoder) throws {
        let box = try decoder.container(keyedBy: CodingKeys.self)
        q = try box.decode(String.self, forKey: .q)
        o = try box.decode([String].self, forKey: .o)
        multi = (try? box.decodeIfPresent(Bool.self, forKey: .multi)) ?? false
        anon = (try? box.decodeIfPresent(Bool.self, forKey: .anon)) ?? false
    }

    /// Модель без голосов; кривой (пустой вопрос, вариантов не 2–10) — nil, сообщение остаётся текстом.
    var model: ChatPoll? {
        guard !q.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty, ChatPoll.optionsRange.contains(o.count) else {
            return nil
        }
        return ChatPoll(question: q, options: o, multi: multi, anon: anon)
    }
}
