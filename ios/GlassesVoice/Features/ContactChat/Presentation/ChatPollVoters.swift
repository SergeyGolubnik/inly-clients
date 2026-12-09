//
//  ChatPollVoters.swift
//  Inly · Экран контакта · Отображение
//
//  Что делает: список проголосовавших опроса (лист «Голоса», C-0070) — вопрос и по варианту имена участников.
//  Зачем: имена считает модель, лист только рисует; в анонимном опросе списка нет (ADR-077 п.4).
//  Связи: ChatPollUi (ChatPollPresentation), ChatPollVotersSheet, ContactChatViewModel+Polls.
//

import Foundation

/// Список проголосовавших (лист «Голоса»): вопрос и по варианту имена участников.
struct ChatPollVoters: Identifiable, Equatable {
    /// Для листа (`.sheet(item:)`): вопрос и число вариантов — свой опрос каждый раз.
    var id: String { question + "#\(options.count)" }

    /// Вариант с именами проголосовавших.
    struct Option: Identifiable, Equatable {
        /// Номер варианта в опросе.
        let index: Int
        /// Текст варианта.
        let text: String
        /// Имена проголосовавших за вариант (в порядке `member_id`).
        let names: [String]

        /// Для списков.
        var id: Int { index }
    }

    /// Вопрос опроса.
    let question: String
    /// Варианты с именами.
    let options: [Option]

    /// Список по опросу `message`: `name` превращает `member_id` в имя (как имя отправителя в группе).
    /// nil — не опрос или опрос анонимный: имён проголосовавших в нём не показывает никто (ADR-077 п.4).
    static func voters(of message: ChatMessage, name: (String) -> String) -> ChatPollVoters? {
        guard !message.deleted, let source = message.poll, !source.anon else { return nil }
        return ChatPollVoters(
            question: source.question,
            options: source.options.enumerated().map { index, text in
                Option(index: index, text: text, names: source.voters(of: index).map(name))
            }
        )
    }
}
