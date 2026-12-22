//
//  ContactChatViewModel+Polls.swift
//  Inly · Экран контакта · Модель
//
//  Что делает: опросы групп (C-0070): открыть лист «Новый опрос» и отправить опрос, проголосовать и отозвать голос,
//  закрыть свой опрос после подтверждения, открыть список проголосовавших неанонимного опроса.
//  Зачем: голос и закрытие — тихие сервисные сообщения, итог считают клиенты (ADR-077), поэтому решения «что можно»
//  принимает строка ленты, а модель только зовёт сервис и следит за листами.
//  Связи: ContactChatViewModel, MessagesService (sendPoll, vote, closePoll), ChatPollUi/ChatPollVoters,
//  ChatPollSheet, ChatPollVotersSheet; аналог на Android — ChatPolls.kt.
//

import Foundation

/// Опросы в чате группы.
extension ContactChatViewModel {
    /// Мой `member_id` группы; nil — личный чат или меня в группе больше нет.
    var myMemberID: String? { groupEntry?.group.myMemberID }

    /// «Опрос» в меню скрепки: лист создания открывается только в группе (ADR-077 п.1).
    func openPollSheet() {
        guard isGroup, canWrite else { return }
        pollSheetShown = true
    }

    /// «Создать опрос»: вопрос и варианты уходят в сервис; кривой опрос не отправляется, лист остаётся открытым.
    func sendPoll(question: String, options: [String], multi: Bool, anon: Bool) async {
        // Вопрос и варианты без лишних пробелов: пустые варианты не считаются.
        let text = question.trimmingCharacters(in: .whitespacesAndNewlines)
        let clean = options.map { $0.trimmingCharacters(in: .whitespacesAndNewlines) }.filter { !$0.isEmpty }
        // Кривой опрос: кнопка листа и так неактивна, но и вызов мимо неё опрос не отправит.
        guard isGroup, canWrite, ChatPoll.isValid(text, clean), let messages else { return }
        pollSheetShown = false
        notice = nil
        if let failure = await messages.sendPoll(question: text, options: clean, multi: multi, anon: anon, to: contactID) {
            notice = failure.noticeText
        }
    }

    /// Голос в опросе сообщения `messageID`: `choices` — номера вариантов (пусто — отозвать голос).
    func votePoll(messageID: String, choices: [Int]) async {
        // Опрос, принимающий голоса, и мой участник группы: без них голосовать некому.
        guard let pollID = openPollID(messageID), let me = myMemberID, let messages else { return }
        if let failure = await messages.vote(contactID: contactID, pollID: pollID, choices: choices, myMemberID: me) {
            notice = failure.noticeText
        }
    }

    /// «Отменить голос»: пустой список вариантов отзывает голос (groups.md § «Опросы»).
    func retractVote(messageID: String) async {
        await votePoll(messageID: messageID, choices: [])
    }

    /// «Закрыть опрос»: сначала вопрос — закрытие необратимо, голоса больше не принимаются (ADR-077 п.2).
    func askClosePoll(messageID: String) {
        guard closablePollID(messageID) != nil else { return }
        pollCloseID = messageID
    }

    /// Вопрос о закрытии закрыт без ответа.
    func cancelClosePoll() {
        pollCloseID = nil
    }

    /// Подтверждено: опрос закрывается сервисным `poll_close` от моего участника группы.
    func closePoll(messageID: String?) async {
        // Опрос из вопроса: закрытие вопроса не должно его терять (ERR-0060).
        let pollID = messageID ?? pollCloseID
        pollCloseID = nil
        guard let pollID, closablePollID(pollID) != nil, let me = myMemberID, let messages else { return }
        if let failure = await messages.closePoll(contactID: contactID, pollID: pollID, myMemberID: me) {
            notice = failure.noticeText
        }
    }

    /// Касание числа голосов: лист «Голоса» неанонимного опроса; в анонимном имён нет — листа тоже (ADR-077 п.4).
    func showVoters(messageID: String) {
        guard let message = message(messageID),
              let voters = ChatPollVoters.voters(of: message, name: { [weak self] in self?.pollVoterName($0) ?? L10n.Groups.memberUnknown })
        else {
            pollVoters = nil
            return
        }
        pollVoters = voters
    }

    /// Список проголосовавших закрыт.
    func closeVoters() {
        pollVoters = nil
    }

    /// Опрос, который ещё принимает голоса: не закрыт, не удалён и уже доставлен (не отложен); иначе nil.
    private func openPollID(_ messageID: String) -> String? {
        guard let message = message(messageID), let poll = message.poll,
              !poll.closed, !message.deleted, message.deliverAt == nil else { return nil }
        return message.id
    }

    /// Свой открытый опрос: закрыть может только автор (groups.md § «Опросы»); иначе nil.
    private func closablePollID(_ messageID: String) -> String? {
        guard let message = message(messageID), let poll = message.poll, message.outgoing, !poll.closed, !message.deleted,
              message.delivery == .sent else { return nil }
        return message.id
    }

    /// Имя проголосовавшего: я — «Ты», мой контакт — его метка, иначе имя, которое он сам писал в группе, иначе «Участник».
    private func pollVoterName(_ memberID: String) -> String {
        if memberID.caseInsensitiveCompare(myMemberID ?? "") == .orderedSame { return L10n.Chat.you }
        if let peer = groupEntry?.member(memberID)?.contactID, let label = service.store.label(for: peer), !label.isEmpty {
            return label
        }
        let written = (messages?.store.messages(for: contactID) ?? [])
            .last { !$0.isUnsent && $0.senderMemberID == memberID }?.senderName?
            .trimmingCharacters(in: .whitespacesAndNewlines)
        guard let written, !written.isEmpty else { return L10n.Groups.memberUnknown }
        return written
    }
}
