//
//  ChatPoll.swift
//  Inly · Сообщения
//
//  Что делает: опрос группы (C-0070, ADR-077) — вопрос, варианты, режимы и голоса участников; считает итог.
//  Зачем: голоса — шифрованные сервисные сообщения, итог считает каждое устройство само (сервер голосов не видит).
//  Связи: поле ChatMessage.poll; голоса применяет MessagesStore.applyPolls; в содержимом — PollContent;
//  Android — ChatPoll.kt; протокол — groups.md § «Опросы».
//

import Foundation

/// Опрос.
struct ChatPoll: Codable, Equatable {
    /// Вопрос.
    var question: String
    /// Варианты (2–10).
    var options: [String]
    /// Можно выбрать несколько.
    var multi = false
    /// Анонимный: кто как голосовал, не показывается.
    var anon = false
    /// Последний голос каждого участника (`member_id` → голос).
    var ballots: [String: PollBallot] = [:]
    /// Автор закрыл опрос.
    var closed = false

    /// Наибольшая длина вопроса.
    static let maxQuestion = 255
    /// Наибольшая длина варианта.
    static let maxOption = 100
    /// Пределы числа вариантов.
    static let optionsRange = 2...10
    /// Префикс запасного текста опроса для старых сборок (groups.md).
    static let textPrefix = "📊 "

    /// Число голосов за каждый вариант.
    var counts: [Int] { options.indices.map { index in ballots.values.filter { $0.choices.contains(index) }.count } }

    /// Сколько участников проголосовало (отозванные не считаются).
    var voters: Int { ballots.values.filter { !$0.choices.isEmpty }.count }

    /// Мой выбор; пусто — не голосовал или отозвал.
    func choices(of memberID: String?) -> [Int] { memberID.flatMap { ballots[$0]?.choices } ?? [] }

    /// Кто выбрал вариант `index`; в анонимном — пусто.
    func voters(of index: Int) -> [String] {
        anon ? [] : ballots.filter { $0.value.choices.contains(index) }.keys.sorted()
    }

    /// Показывать итог участнику `memberID`: после своего голоса, после закрытия, автору — всегда.
    func showsResults(_ memberID: String?, author: Bool) -> Bool {
        author || closed || !choices(of: memberID).isEmpty
    }

    /// Номера, годные для опроса: в пределах вариантов, без повторов, по порядку; одиночный — один.
    func valid(_ choices: [Int]) -> [Int] {
        let clean = Array(Set(choices.filter { options.indices.contains($0) })).sorted()
        return multi ? clean : Array(clean.prefix(1))
    }

    /// Опрос после голоса `ballot` участника `memberID`: закрытый не меняется; принимается только голос новее прежнего.
    func voted(_ memberID: String, _ ballot: PollBallot) -> ChatPoll {
        if closed { return self }
        if let old = ballots[memberID], !ballot.newer(than: old) { return self }
        var copy = self
        copy.ballots[memberID] = PollBallot(choices: valid(ballot.choices), at: ballot.at, seq: ballot.seq)
        return copy
    }

    /// Опрос годен к отправке: вопрос и 2–10 непустых вариантов в пределах длины.
    static func isValid(_ question: String, _ options: [String]) -> Bool {
        let q = question.trimmingCharacters(in: .whitespacesAndNewlines)
        return !q.isEmpty && q.count <= maxQuestion && optionsRange.contains(options.count)
            && options.allSatisfy {
                let o = $0.trimmingCharacters(in: .whitespacesAndNewlines)
                return !o.isEmpty && o.count <= maxOption
            }
    }
}
