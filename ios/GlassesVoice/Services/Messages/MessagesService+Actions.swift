//
//  MessagesService+Actions.swift
//  Inly · Сервисы / Сообщения
//
//  Что делает: действия с сообщениями — отправить (сразу в ленту «отправляется», затем id сервера или «не
//  отправлено»), повторить, изменить и удалить у всех (только своё, в любой момент — вопрос 25), удалить у себя,
//  реакция, «печатает…» с паузой, ответ из уведомления.
//  Зачем: 2.0-B, Ф9 — экран чата только пересылает намерения; повтор отправки тем же `client_id` сервер не дублирует.
//  Связи: MessagesService, MessagesStore, MessagesBackendProviding, MessageFailure.
//

import Foundation

/// Действия с сообщениями.
extension MessagesService {
    // MARK: - Отправка

    /// Отправляет текст контакту; nil — принято сервером, иначе отказ (сообщение остаётся в ленте «не отправлено»).
    /// `mentions` — упоминания участников группы в `text` (C-0052; смещения — в необрезанном тексте);
    /// `linkPreview` — превью первой ссылки без картинки (C-0053); `deliverAt` — отложенное (C-0069, ADR-076): уходит
    /// на сервер сразу, собеседнику — в это время.
    @discardableResult
    func send(text: String, to contactID: String, replyTo: String? = nil, forwarded: Bool = false,
              mentions: [ChatMention] = [], linkPreview: LinkPreview? = nil, deliverAt: Date? = nil) async -> MessageFailure? {
        let trimmed = text.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty else { return nil }
        // Ключ идемпотентности — он же id до ответа сервера.
        let clientID = UUID().uuidString.lowercased()
        var message = ChatMessage(id: clientID, clientID: clientID, contactID: contactID, outgoing: true, text: trimmed,
                                  replyTo: replyTo, forwarded: forwarded, createdAt: now(), delivery: .sending)
        // Упоминания — только в группе, сдвинутые на обрезанное начало.
        if GroupChat.groupID(contactID) != nil {
            let marks = ChatMention.valid(trimmed, ChatMention.shifted(mentions, by: ChatMention.leadingTrim(text)))
            message.mentions = marks.isEmpty ? nil : marks
        }
        if var preview = linkPreview, preview.fits(trimmed) {
            preview.image = false
            message.linkPreview = preview
        }
        // Срок — таймер чата в момент написания (ADR-075); пересланное получает таймер этого чата.
        message.disappearS = timerForNew(contactID)
        message.deliverAt = deliverAt
        store.insert(message)
        store.setDraft("", for: contactID)
        sendTyping(false, contactID: contactID)
        typingSentAt[contactID] = nil
        return await deliver(clientID: clientID, contactID: contactID)
    }

    /// Отдельный текст без сброса черновика. Время нажатия переживает задержку и повтор с тем же client_id.
    @discardableResult
    func sendArrival(text: String, to contactID: String, kind: ArrivalMark.Kind = .arrived) async -> MessageFailure? {
        let phrase = text.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !phrase.isEmpty, phrase.utf16.count <= ArrivalMark.phraseMax, !contactID.isEmpty else { return .rejected }
        let clientID = UUID().uuidString.lowercased()
        let date = now()
        let format = DateFormatter()
        format.locale = Locale(identifier: "en_US_POSIX")
        format.dateFormat = "yyyy-MM-dd HH:mm"
        let message = ChatMessage(id: clientID, clientID: clientID, contactID: contactID, outgoing: true,
                                  text: phrase + " · " + format.string(from: date), createdAt: date,
                                  delivery: .sending, disappearS: timerForNew(contactID), arrival: true,
                                  arrivalMark: .at(kind, phrase: phrase, date: date))
        store.insert(message)
        store.flush()
        return await deliver(clientID: clientID, contactID: contactID)
    }

    /// SOS или отбой (C-0117): отдельное сообщение в личный чат, поле набора и ответ не трогает.
    @discardableResult
    func sendSos(text: String, to contactID: String, _ mark: SosMark) async -> MessageFailure? {
        guard !text.isEmpty, !contactID.isEmpty, !GroupChat.isGroup(contactID), mark.isValid else { return .rejected }
        let clientID = UUID().uuidString.lowercased()
        let date = now()
        let format = DateFormatter()
        format.locale = Locale(identifier: "en_US_POSIX")
        format.dateFormat = "yyyy-MM-dd HH:mm"
        store.insert(ChatMessage(id: clientID, clientID: clientID, contactID: contactID, outgoing: true,
                                 text: text + " · " + format.string(from: date), createdAt: date,
                                 delivery: .sending, disappearS: timerForNew(contactID), sos: mark))
        store.flush()
        return await deliver(clientID: clientID, contactID: contactID)
    }

    /// Геопозиция (C-0118): отдельное сообщение, поле набора и ответ не трогает; `onQueued` — `client_id` до отправки.
    @discardableResult
    func sendLocation(text: String, to contactID: String, _ location: ChatLocation,
                      onQueued: (String) -> Void = { _ in }) async -> MessageFailure? {
        guard !text.isEmpty, !contactID.isEmpty, location.hasPoint else { return .rejected }
        let clientID = UUID().uuidString.lowercased()
        let message = ChatMessage(id: clientID, clientID: clientID, contactID: contactID, outgoing: true, text: text,
                                  createdAt: now(), delivery: .sending, disappearS: timerForNew(contactID), location: location)
        store.insert(message)
        store.flush()
        onQueued(clientID)
        cleaner.reschedule()
        return await deliver(clientID: clientID, contactID: contactID)
    }

    /// Покупка сразу видна офлайн. До первого запроса сохраняем операцию и client_id для повтора.
    @discardableResult
    func changeShopping(_ change: ShoppingChange, to contactID: String) async -> MessageFailure? {
        guard let shop = change.normalized else { return .rejected }
        return await sendGroupData(to: contactID) { $0.shop = shop }
    }

    /// Событие сразу видно офлайн и уходит теми же правилами, что и покупка (C-0115).
    @discardableResult
    func changeCalendar(_ change: CalendarChange, to contactID: String) async -> MessageFailure? {
        guard let cal = change.normalized else { return .rejected }
        return await sendGroupData(to: contactID) { $0.cal = cal }
    }

    /// Тихое содержимое обычной группы: строка истории записана до первого запроса.
    func sendGroupData(to contactID: String, fill: (inout ChatMessage) -> Void) async -> MessageFailure? {
        guard let groupID = GroupChat.groupID(contactID), groups?.find(groupID)?.group.isChannel != true else { return .rejected }
        let clientID = UUID().uuidString.lowercased()
        var message = ChatMessage(id: clientID, clientID: clientID, contactID: contactID, outgoing: true,
                                  createdAt: now(), delivery: .sending)
        fill(&message)
        store.insert(message)
        store.flush()
        return await deliver(clientID: clientID, contactID: contactID)
    }

    /// Повторяет отправку «не отправлено» тем же `client_id`.
    @discardableResult
    func retry(messageID: String, contactID: String) async -> MessageFailure? {
        guard let message = store.message(id: messageID, contactID: contactID), message.outgoing, message.delivery == .failed,
              let clientID = message.clientID else { return nil }
        store.update(id: clientID, contactID: contactID) { $0.delivery = .sending; $0.failureCode = nil }
        return await deliver(clientID: clientID, contactID: contactID)
    }

    /// Автоотправка после возвращения сети (C-0033): свои «не отправлено» с отказом `network` по всем чатам по порядку
    /// написания, по одному тем же `client_id`; новая ошибка сети — стоп до следующего открытия канала.
    func resendPending() async {
        guard !resending else { return }
        resending = true
        defer { resending = false }
        // Очередь по порядку написания.
        let queue = store.archive.chats.values.joined()
            .filter { $0.outgoing && $0.delivery == .failed && $0.failureCode == "network" && $0.clientID != nil }
            .sorted { ($0.createdAt, $0.id) < ($1.createdAt, $1.id) }
        for message in queue {
            guard let clientID = message.clientID else { continue }
            if case .network = await retry(messageID: clientID, contactID: message.contactID) { break }
        }
    }

    /// Отправляет вложение (файл уже в папке вложений) с подписью; nil — принято сервером, иначе «не отправлено».
    /// `linkPreview` с `image` — вложение и есть картинка превью ссылки из подписи (C-0053, ADR-073); `deliverAt` —
    /// отложенное (C-0069): файл загружается сразу, собеседнику — в это время.
    @discardableResult
    func send(attachment: ChatAttachment, caption: String, to contactID: String, replyTo: String? = nil, forwarded: Bool = false,
              linkPreview: LinkPreview? = nil, deliverAt: Date? = nil) async -> MessageFailure? {
        let trimmed = caption.trimmingCharacters(in: .whitespacesAndNewlines)
        // Ключ идемпотентности — он же id до ответа сервера.
        let clientID = UUID().uuidString.lowercased()
        var message = ChatMessage(id: clientID, clientID: clientID, contactID: contactID, outgoing: true,
                                  text: trimmed.isEmpty ? nil : trimmed, replyTo: replyTo, forwarded: forwarded, createdAt: now(),
                                  delivery: .sending, attachment: attachment)
        if let linkPreview, linkPreview.fits(message.text) { message.linkPreview = linkPreview }
        message.disappearS = timerForNew(contactID)
        message.deliverAt = deliverAt
        store.insert(message)
        return await deliver(clientID: clientID, contactID: contactID)
    }

    /// Переносит своё отложенное, уже принятое сервером, на `deliverAt`; nil — отправить сейчас (C-0069, ADR-076).
    @discardableResult
    func reschedule(messageID: String, contactID: String, deliverAt: Date?) async -> MessageFailure? {
        guard let message = store.message(id: messageID, contactID: contactID), message.outgoing, message.isScheduled,
              message.delivery == .sent else { return .notFound }
        do {
            let sent = try await backend.schedule(id: message.id, deliverAt: deliverAt)
            store.update(id: message.id, contactID: contactID) {
                $0.seq = sent.seq ?? $0.seq
                $0.deliverAt = sent.deliverAt
                if sent.deliverAt == nil {
                    // Отправлено сейчас: время и срок исчезающего — от сервера.
                    $0.createdAt = sent.createdAt
                    $0.expiresAt = $0.disappearS.flatMap { $0 > 0 ? sent.createdAt.addingTimeInterval(TimeInterval($0)) : nil }
                }
            }
            cleaner.reschedule()
            return nil
        } catch {
            return MessageFailure(error)
        }
    }

    /// Отправка на сервер своего сообщения из истории (вложение — сначала файл частями).
    private func deliver(clientID: String, contactID: String) async -> MessageFailure? {
        guard let message = store.message(id: clientID, contactID: contactID),
              message.text != nil || message.attachment != nil || message.isService || message.isGroupData else { return nil }
        // Начало трансляции пролежало в очереди весь срок: показывать уже нечего (C-0118).
        if message.location?.isOver(now()) == true {
            store.update(id: clientID, contactID: contactID) {
                $0.location = $0.location?.finished()
                $0.delivery = .failed
                $0.failureCode = MessageFailure.rejected.code
            }
            return .rejected
        }
        let text = message.text ?? ""
        // Тело запроса.
        var outgoing = OutgoingMessage(clientID: clientID, contactID: contactID, text: text,
                                       replyTo: message.replyTo, forwarded: message.forwarded)
        outgoing.mentions = message.displayMentions
        outgoing.mentionIDs = mentionIDs(message)
        outgoing.linkPreview = message.displayLinkPreview
        outgoing.videoNote = message.attachment?.isVideoNote == true
        outgoing.stickerEmoji = message.attachment?.stickerEmoji
        outgoing.disappearS = message.disappearS
        outgoing.disappearSet = message.disappearSet
        outgoing.poll = message.poll.map { ChatPoll(question: $0.question, options: $0.options, multi: $0.multi, anon: $0.anon) }
        outgoing.sticker = message.sticker
        outgoing.shop = message.shop
        outgoing.cal = message.cal
        outgoing.alb = message.alb
        outgoing.arrival = message.arrival
        outgoing.arrivalMark = message.arrivalMark
        outgoing.sos = message.sos
        outgoing.location = message.location?.remaining(now())
        defer { if message.sealedOnly { store.flush() } }
        // Отложенное, чьё время уже подошло (повтор после сбоя), уходит сразу: сервер не принимает прошлое.
        outgoing.deliverAt = message.deliverAt.flatMap { $0 >= now().addingTimeInterval(Self.scheduleLeadSeconds) ? $0 : nil }
        do {
            if message.attachment != nil { outgoing.attachmentID = try await uploadAttachment(clientID: clientID, contactID: contactID) }
            let sent = try await backend.send(outgoing)
            store.update(id: clientID, contactID: contactID) {
                $0.id = sent.id
                $0.seq = sent.seq ?? $0.seq
                $0.delivery = .sent
                $0.failureCode = nil
                // Отложенное (C-0069) до доставки не исчезает; сервер без `deliver_at` — отправил сразу.
                $0.deliverAt = sent.deliverAt
                // Отсчёт исчезающего — от времени сервера (ADR-075).
                if let dt = $0.disappearS, dt > 0, sent.deliverAt == nil {
                    $0.expiresAt = sent.createdAt.addingTimeInterval(TimeInterval(dt))
                }
            }
            if message.alb?.copy != nil { releaseCopy(message, id: sent.id) }
            if message.isGroupData { store.compactGroupData(contactID) }
            cleaner.reschedule()
            log.note(.talk, "сообщения: отправлено (\(text.count) знаков\(message.attachment.map { ", \($0.kind.rawValue)" } ?? ""))")
            return nil
        } catch {
            let failure = MessageFailure(error)
            if message.alb?.copy != nil, failure.code == Self.attachmentMissing {
                // Файл копии стёрли очисткой хранилища: повтор невозможен, очередь не держим.
                store.remove(id: clientID, contactID: contactID)
                return failure
            }
            store.update(id: clientID, contactID: contactID) {
                $0.delivery = .failed
                $0.failureCode = failure.code
                $0.attachment?.transfer = .idle
            }
            log.note(.talk, "сообщения: не отправлено (\(failure.code))")
            return failure
        }
    }

    /// Файла вложения на телефоне нет: загружать нечего.
    static let attachmentMissing = "attachment_missing"

    /// Копия для нового участника ушла: второй такой же файл на телефоне не нужен, исходное фото остаётся.
    private func releaseCopy(_ message: ChatMessage, id: String) {
        store.update(id: id, contactID: message.contactID) { $0.attachment?.localFile = nil }
        if let name = message.attachment?.localFile { store.files?.remove(name) }
    }

    /// Отложенное ближе этого уходит сразу: сервер принимает `deliver_at` не раньше чем через минуту (C-0069).
    static let scheduleLeadSeconds: TimeInterval = 60

    /// Срок нового сообщения чата: текущий таймер; выключен — nil.
    private func timerForNew(_ contactID: String) -> Int? {
        let timer = disappearTimer(contactID)
        return timer > 0 ? timer : nil
    }

    // MARK: - Исчезающие (C-0068)

    /// Таймер исчезающих чата сейчас, секунды; `0` — выключен: группа — открытое `disappear_s`, личный — последняя
    /// строка `svc: "dt"`.
    func disappearTimer(_ contactID: String) -> Int {
        store.chatTimer(contactID, groupTimer: groupTimer)
    }

    /// Меняет таймер личного чата сервисным сообщением `svc: "dt"` (`seconds` = `0` — выключить); строка появляется
    /// в ленте сразу, отправка — как у обычного. Таймер группы меняет GroupsService.setDisappear.
    @discardableResult
    func setDisappearTimer(_ contactID: String, seconds: Int) async -> MessageFailure? {
        guard GroupChat.groupID(contactID) == nil, seconds >= 0, seconds != disappearTimer(contactID) else { return nil }
        let clientID = UUID().uuidString.lowercased()
        var message = ChatMessage(id: clientID, clientID: clientID, contactID: contactID, outgoing: true, createdAt: now(),
                                  delivery: .sending)
        message.disappearSet = seconds
        store.insert(message)
        return await deliver(clientID: clientID, contactID: contactID)
    }

    /// Стикер (C-0072, ADR-079): в содержимом ссылка `st`, текст — эмодзи (старые сборки видят эмодзи); `replyTo` —
    /// ответ, `forwarded` — пересылка (ссылкой, без перезаливки), `deliverAt` — отложить (C-0069).
    @discardableResult
    func sendSticker(_ sticker: ChatSticker, to contactID: String, replyTo: String? = nil, forwarded: Bool = false,
                     deliverAt: Date? = nil) async -> MessageFailure? {
        guard sticker.isValid else { return nil }
        let clientID = UUID().uuidString.lowercased()
        var message = ChatMessage(id: clientID, clientID: clientID, contactID: contactID, outgoing: true,
                                  text: sticker.emoji, replyTo: replyTo, forwarded: forwarded, createdAt: now(),
                                  delivery: .sending)
        message.sticker = sticker
        message.disappearS = timerForNew(contactID)
        message.deliverAt = deliverAt
        store.insert(message)
        return await deliver(clientID: clientID, contactID: contactID)
    }

    /// Опрос в группе (C-0070, ADR-077): `question` и 2–10 вариантов; `multi` — можно несколько, `anon` — без имён
    /// проголосовавших; `deliverAt` — отложить. Сообщение с запасным текстом «📊 вопрос» и `poll`, дальше — как текст.
    @discardableResult
    func sendPoll(question: String, options: [String], multi: Bool, anon: Bool, to contactID: String,
                  deliverAt: Date? = nil) async -> MessageFailure? {
        let q = question.trimmingCharacters(in: .whitespacesAndNewlines)
        let o = options.map { $0.trimmingCharacters(in: .whitespacesAndNewlines) }.filter { !$0.isEmpty }
        guard GroupChat.groupID(contactID) != nil, ChatPoll.isValid(q, o) else { return nil }
        let clientID = UUID().uuidString.lowercased()
        var message = ChatMessage(id: clientID, clientID: clientID, contactID: contactID, outgoing: true,
                                  text: ChatPoll.textPrefix + q, createdAt: now(), delivery: .sending)
        message.poll = ChatPoll(question: q, options: o, multi: multi, anon: anon)
        message.disappearS = timerForNew(contactID)
        message.deliverAt = deliverAt
        store.insert(message)
        return await deliver(clientID: clientID, contactID: contactID)
    }

    /// Голос в опросе `pollID` (пусто — отозвать); `myMemberID` — мой участник группы. Тихое сервисное: без пуша и без
    /// строки в ленте; итог меняется после ответа сервера.
    @discardableResult
    func vote(contactID: String, pollID: String, choices: [Int], myMemberID: String) async -> MessageFailure? {
        guard let target = openPoll(contactID, pollID), let poll = target.poll else { return nil }
        let clean = poll.valid(choices)
        return await sendPollAction(target, choices: clean) { at, seq in
            PollAction(pollID: target.id, memberID: myMemberID, ballot: PollBallot(choices: clean, at: at, seq: seq))
        }
    }

    /// Закрывает свой опрос `pollID`: голоса больше не принимаются ни на одном устройстве.
    @discardableResult
    func closePoll(contactID: String, pollID: String, myMemberID: String) async -> MessageFailure? {
        guard let target = openPoll(contactID, pollID), target.outgoing else { return nil }
        return await sendPollAction(target, choices: nil) { _, _ in
            PollAction(pollID: target.id, memberID: target.senderMemberID ?? myMemberID, ballot: nil)
        }
    }

    /// Опрос, который ещё принимает голоса: не закрыт, не удалён, уже доставлен; иначе nil.
    private func openPoll(_ contactID: String, _ pollID: String) -> ChatMessage? {
        guard let target = store.message(id: pollID, contactID: contactID), target.poll?.closed == false,
              !target.deleted, !target.isUnsent else { return nil }
        return target
    }

    /// Шлёт голос (`choices`) или закрытие (nil) опроса `target` с `silent`; итог `action` от времени и курсора сервера.
    private func sendPollAction(_ target: ChatMessage, choices: [Int]?,
                                action: (Date, Int) -> PollAction) async -> MessageFailure? {
        var outgoing = OutgoingMessage(clientID: UUID().uuidString.lowercased(), contactID: target.contactID, text: "")
        outgoing.pollID = target.id
        outgoing.choices = choices
        do {
            let sent = try await backend.send(outgoing)
            store.applyPoll(contactID: target.contactID, action(sent.createdAt, sent.seq ?? 0))
            return nil
        } catch {
            let failure = MessageFailure(error)
            log.note(.talk, "опрос: не отправлено (\(failure.code))")
            return failure
        }
    }

    /// Открытый список `mentions` (ADR-072): упомянутые и автор сообщения, на которое ответ (если не моё), — им пуш
    /// придёт и при «без звука». В личном чате — пусто.
    private func mentionIDs(_ message: ChatMessage) -> [String] {
        guard GroupChat.groupID(message.contactID) != nil else { return [] }
        var ids = message.displayMentions.map { $0.memberID.lowercased() }
        if let reply = message.replyTo, let quoted = store.message(id: reply, contactID: message.contactID), !quoted.outgoing,
           let author = quoted.senderMemberID?.lowercased() {
            ids.append(author)
        }
        var seen = Set<String>()
        return Array(ids.filter { seen.insert($0).inserted }.prefix(ChatMention.max))
    }

    // MARK: - Изменить, удалить, реакция

    /// Изменяет своё отправленное сообщение; nil — готово.
    @discardableResult
    func edit(messageID: String, contactID: String, text: String) async -> MessageFailure? {
        let trimmed = text.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty, let message = store.message(id: messageID, contactID: contactID), message.outgoing,
              message.delivery == .sent, !message.deleted, message.arrivalMark == nil, message.location == nil, message.sos == nil,
              trimmed != message.text else { return nil }
        // Упоминания переезжают в новый текст, если их «@Имя» в нём осталось (C-0052).
        let mentions = ChatMention.carried(old: message.text, new: trimmed, message.mentions)
        // Превью остаётся, только если первая ссылка та же (C-0053): правка вложение не меняет.
        let preview = message.linkPreview.flatMap { LinkPreview.firstLink(trimmed) == $0.url ? $0 : nil }
        do {
            try await backend.edit(id: message.id, text: trimmed, contactID: contactID, mentions: mentions,
                                   linkPreview: preview, requireSealed: message.sealedOnly)
            store.update(id: message.id, contactID: contactID) {
                $0.text = trimmed
                $0.editedAt = self.now()
                $0.linkPreview = preview
                $0.mentions = mentions.isEmpty ? nil : mentions
            }
            return nil
        } catch {
            return MessageFailure(error)
        }
    }

    /// Удаляет сообщение только у себя (в том числе «не отправлено»).
    func deleteForMe(messageID: String, contactID: String) {
        store.remove(id: messageID, contactID: contactID)
    }

    /// Удаляет своё отправленное сообщение у всех; nil — готово.
    @discardableResult
    func deleteForEveryone(messageID: String, contactID: String) async -> MessageFailure? {
        guard let message = store.message(id: messageID, contactID: contactID), message.outgoing, message.delivery == .sent else { return nil }
        // Альбомы с этим фото: у новичков лежит копия, её убирает отдельное изъятие (ADR-107).
        let drops = GroupAlbums.dropEverywhere(store.messages(for: contactID), message.id)
        do {
            try await backend.deleteForEveryone(id: message.id)
            store.update(id: message.id, contactID: contactID) {
                $0.deleted = true
                $0.text = nil
                $0.arrivalMark = nil
                $0.location = nil
                $0.sos = nil
            }
            for change in drops { await changeAlbum(change, to: contactID) }
            return nil
        } catch {
            return MessageFailure(error)
        }
    }

    /// Реакция: та же ещё раз — снять; сервер — в фоне (ошибка — вернуть как было).
    func react(messageID: String, contactID: String, emoji: String) async {
        guard let message = store.message(id: messageID, contactID: contactID), message.delivery == .sent, !message.deleted else { return }
        // Новая реакция (повтор той же — снять).
        let value: String? = message.reactionMine == emoji ? nil : emoji
        let previous = message.reactionMine
        store.update(id: message.id, contactID: contactID) { $0.reactionMine = value }
        do {
            try await backend.react(id: message.id, emoji: value)
        } catch {
            store.update(id: message.id, contactID: contactID) { $0.reactionMine = previous }
        }
    }

    /// Общий закреп на сервере (Ф9c часть 2); на этом iPhone закреп уже стоит — сбой только в журнал (старый сервер).
    func pin(messageID: String, pinned: Bool) async {
        do {
            try await backend.pin(id: messageID, pinned: pinned)
        } catch {
            log.note(.talk, "сообщения: закреп не ушёл на сервер (\(MessageFailure(error).code))")
        }
    }

    // MARK: - «Печатает…», уведомление

    /// Пользователь печатает: «печатает…» собеседнику не чаще раза в `MessagesTuning.typingThrottle`.
    func userTyped(in contactID: String) {
        if let last = typingSentAt[contactID], now().timeIntervalSince(last) < MessagesTuning.typingThrottle { return }
        typingSentAt[contactID] = now()
        sendTyping(true, contactID: contactID)
    }

    /// Ответ из уведомления (iPhone, часы — диктовка): отправка без открытия приложения; история пишется на диск сразу —
    /// после ответа iOS может усыпить приложение раньше отложенной записи, а свой текст сервер не возвращает.
    func replyFromNotification(text: String, contactID: String) async -> Bool {
        let accepted = await send(text: text, to: contactID) == nil
        store.flush()
        return accepted
    }
}
