//
//  ChatPollPresentation.swift
//  Inly · Экран контакта · Отображение
//
//  Что делает: карточка опроса в ленте (C-0070): вопрос, варианты с числом голосов и долей, режимы, признак закрытия,
//  сколько участников проголосовало и что можно сделать — голосовать, закрыть, смотреть итог; список проголосовавших
//  (лист «Голоса») — вопрос и по варианту имена.
//  Зачем: правила показа итога (после своего голоса, после закрытия, автору — всегда) считает ядро (ADR-077), карточка
//  только рисует готовые числа, поэтому их можно проверить тестом (ADR-0009).
//  Связи: поле ChatMessageRow.poll; строит ChatMessageRow из ChatPoll; рисуют ChatPollCard, ChatPollVotersSheet;
//  модель экрана — ContactChatViewModel+Polls; Android — ChatPollUi.kt.
//

import Foundation

/// Опрос в пузыре.
struct ChatPollUi: Equatable {
    /// Вариант опроса с числом голосов и долей.
    struct Option: Identifiable, Equatable {
        /// Номер варианта в опросе (голос — этими номерами).
        let index: Int
        /// Текст варианта.
        let text: String
        /// Сколько голосов за вариант.
        let count: Int
        /// Доля от проголосовавших, целых процентов.
        let percent: Int
        /// Мой выбор.
        let mine: Bool

        /// Для списков.
        var id: Int { index }
    }

    /// Вопрос опроса.
    let question: String
    /// Варианты с числом голосов и долей.
    let options: [Option]
    /// Можно выбрать несколько вариантов.
    let multi: Bool
    /// Анонимный: имён проголосовавших нет.
    let anon: Bool
    /// Автор закрыл опрос.
    let closed: Bool
    /// Сколько участников проголосовало.
    let votersCount: Int
    /// Показывать итог: после своего голоса, после закрытия и автору — всегда.
    let showResults: Bool
    /// Можно голосовать: опрос не закрыт, не удалён и не отложен.
    let canVote: Bool
    /// Можно закрыть: свой и открытый.
    let canClose: Bool

    /// Доля голосов `count` от `voters` целыми процентами; голосов нет — `0` (ADR-077 п.5).
    static func percent(count: Int, voters: Int) -> Int {
        guard voters > 0 else { return 0 }
        return Int((Double(count) * 100 / Double(voters)).rounded())
    }

    /// Карточка опроса сообщения; nil — не опрос, удалён или голосовать некому (личный чат).
    /// `myMemberID` — мой участник группы: по нему отмечается мой выбор и решается, виден ли итог.
    static func card(of message: ChatMessage, myMemberID: String?) -> ChatPollUi? {
        // Удалённый опрос карточки не имеет: пузырь показывает «Сообщение удалено».
        guard !message.deleted, let source = message.poll else { return nil }
        // Число голосов за каждый вариант и сколько участников проголосовало.
        let counts = source.counts
        let voters = source.voters
        // Мой выбор: свои варианты отмечены в карточке.
        let mine = Set(source.choices(of: myMemberID))
        return ChatPollUi(
            question: source.question,
            options: source.options.enumerated().map { index, text in
                Option(index: index, text: text, count: counts[index],
                       percent: percent(count: counts[index], voters: voters), mine: mine.contains(index))
            },
            multi: source.multi,
            anon: source.anon,
            closed: source.closed,
            votersCount: voters,
            showResults: source.showsResults(myMemberID, author: message.outgoing),
            // Голосовать нельзя в закрытом, удалённом и ещё не доставленном (отложенном) опросе.
            canVote: !source.closed && message.deliverAt == nil,
            // Закрыть может только автор опроса (groups.md § «Опросы»).
            canClose: message.outgoing && !source.closed
        )
    }
}
