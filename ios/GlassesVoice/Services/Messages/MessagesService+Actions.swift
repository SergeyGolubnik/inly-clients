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
    @discardableResult
    func send(text: String, to contactID: String, replyTo: String? = nil, forwarded: Bool = false) async -> MessageFailure? {
        let trimmed = text.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty else { return nil }
        // Ключ идемпотентности — он же id до ответа сервера.
        let clientID = UUID().uuidString.lowercased()
        store.insert(ChatMessage(id: clientID, clientID: clientID, contactID: contactID, outgoing: true, text: trimmed,
                                 replyTo: replyTo, forwarded: forwarded, createdAt: now(), delivery: .sending))
        store.setDraft("", for: contactID)
        sendTyping(false, contactID: contactID)
        typingSentAt[contactID] = nil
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
    @discardableResult
    func send(attachment: ChatAttachment, caption: String, to contactID: String, replyTo: String? = nil, forwarded: Bool = false) async -> MessageFailure? {
        let trimmed = caption.trimmingCharacters(in: .whitespacesAndNewlines)
        // Ключ идемпотентности — он же id до ответа сервера.
        let clientID = UUID().uuidString.lowercased()
        store.insert(ChatMessage(id: clientID, clientID: clientID, contactID: contactID, outgoing: true, text: trimmed.isEmpty ? nil : trimmed,
                                 replyTo: replyTo, forwarded: forwarded, createdAt: now(), delivery: .sending,
                                 attachment: attachment))
        return await deliver(clientID: clientID, contactID: contactID)
    }

    /// Отправка на сервер своего сообщения из истории (вложение — сначала файл частями).
    private func deliver(clientID: String, contactID: String) async -> MessageFailure? {
        guard let message = store.message(id: clientID, contactID: contactID), message.text != nil || message.attachment != nil else { return nil }
        let text = message.text ?? ""
        // Тело запроса.
        var outgoing = OutgoingMessage(clientID: clientID, contactID: contactID, text: text,
                                       replyTo: message.replyTo, forwarded: message.forwarded)
        do {
            if message.attachment != nil { outgoing.attachmentID = try await uploadAttachment(clientID: clientID, contactID: contactID) }
            let sent = try await backend.send(outgoing)
            store.update(id: clientID, contactID: contactID) {
                $0.id = sent.id
                $0.seq = sent.seq ?? $0.seq
                $0.delivery = .sent
                $0.failureCode = nil
            }
            log.note(.talk, "сообщения: отправлено (\(text.count) знаков\(message.attachment.map { ", \($0.kind.rawValue)" } ?? ""))")
            return nil
        } catch {
            let failure = MessageFailure(error)
            store.update(id: clientID, contactID: contactID) {
                $0.delivery = .failed
                $0.failureCode = failure.code
                $0.attachment?.transfer = .idle
            }
            log.note(.talk, "сообщения: не отправлено (\(failure.code))")
            return failure
        }
    }

    // MARK: - Изменить, удалить, реакция

    /// Изменяет своё отправленное сообщение; nil — готово.
    @discardableResult
    func edit(messageID: String, contactID: String, text: String) async -> MessageFailure? {
        let trimmed = text.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty, let message = store.message(id: messageID, contactID: contactID), message.outgoing,
              message.delivery == .sent, !message.deleted, trimmed != message.text else { return nil }
        do {
            try await backend.edit(id: message.id, text: trimmed, contactID: contactID)
            store.update(id: message.id, contactID: contactID) {
                $0.text = trimmed
                $0.editedAt = self.now()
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
        do {
            try await backend.deleteForEveryone(id: message.id)
            store.update(id: message.id, contactID: contactID) {
                $0.deleted = true
                $0.text = nil
            }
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
