//
//  ContactChatViewModel+Messages.swift
//  Inly · Экран контакта · Модель
//
//  Что делает: намерения ленты и композера — отправить или сохранить изменение, ответить, изменить, копировать,
//  удалить у себя / у всех, реакция, касание пузыря (оригинал / повтор), переслать (жалоб в личных чатах нет —
//  ADR-024).
//  Зачем: 2.0-B, Ф9 — «как в WhatsApp» (владелец 12.10): долгое нажатие — ответить / переслать / копировать / изменить /
//  удалить / реакция / показать оригинал; вью только пересылает намерения (ADR-0009).
//  Связи: ContactChatViewModel, MessagesService(+Actions), ChatMessageRow, MessageFailure+Display.
//

import Foundation

/// Действия с сообщениями экрана контакта.
extension ContactChatViewModel {
    /// «Отправить»: новое сообщение (с цитатой, если отвечаем) или сохранить изменение.
    func send() async {
        let text = composerText.trimmingCharacters(in: .whitespacesAndNewlines)
        guard canWrite, !text.isEmpty, let messages else { return }
        guard text.count <= maxChars() else {
            notice = L10n.Chat.failureTooLong
            return
        }
        notice = nil
        if let editingID {
            self.editingID = nil
            composerText = messages.store.draft(for: contactID)
            // Новые упоминания при правке не появляются (C-0052).
            clearMentions()
            if let failure = await messages.edit(messageID: editingID, contactID: contactID, text: text) { notice = failure.noticeText }
            return
        }
        // Ответ на (до очистки полоски).
        let replyTo = replyingToID.flatMap(message)?.id
        // Упоминания — по необрезанному тексту поля и до его очистки (C-0052).
        let marks = mentions(in: composerText)
        // Готовое превью ссылки — тоже до очистки поля: плашка убирается (C-0053).
        let draft = takeLinkDraft(for: text)
        replyingToID = nil
        composerText = ""
        clearMentions()
        clearAgainIfRestored(text)
        // Картинка превью уходит вложением сообщения, если упоминаний нет (ADR-073): сервер видит фото с подписью.
        if let draft, let image = draft.image, marks.isEmpty {
            // Файл теперь принадлежит сообщению — и после неудачной отправки тоже (повтор берёт его же).
            linkDrafts?.consumed(draft)
            await messages.send(attachment: image, caption: text, to: contactID, replyTo: replyTo, linkPreview: draft.preview)
            return
        }
        // Превью без картинки: файл брошенной картинки убирается.
        if let draft { linkDrafts?.discard(draft) }
        // Вложение ушло бы вместо картинки превью — с упоминаниями картинка не отправляется.
        await messages.send(text: text, to: contactID, replyTo: replyTo, mentions: marks, linkPreview: draft.map(previewText(of:)))
    }

    /// Превью для отправки текстом: только поля, без картинки (картинка — вложение или её нет).
    private func previewText(of draft: LinkPreviewDraft) -> LinkPreview {
        var preview = draft.preview
        preview.image = false
        return preview
    }

    /// Клавиатура iOS иногда возвращает отправленный текст в поле (автоисправление дописывает слово после очистки —
    /// первая отправка, приёмка 15.10, ERR-0228): если в поле снова он — очистить ещё раз (сразу, через 150 и 400 мс).
    func clearAgainIfRestored(_ sent: String) {
        Task { @MainActor [weak self] in
            for delay in Self.restoredTextChecks {
                try? await Task.sleep(for: .milliseconds(delay))
                guard let self else { return }
                if self.composerText.trimmingCharacters(in: .whitespacesAndNewlines) == sent { self.composerText = "" }
            }
        }
    }

    /// Крестик полоски: отменить ответ или изменение (при изменении вернуть черновик).
    func cancelAccessory() {
        // Превью отменённого ответа или изменения больше не нужно (C-0053).
        clearLinkPreview()
        linkDismissedURL = nil
        if editingID != nil {
            editingID = nil
            composerText = messages?.store.draft(for: contactID) ?? ""
        }
        replyingToID = nil
        clearMentions()
    }

    /// «Ответить».
    func reply(_ row: ChatMessageRow) {
        guard row.canReply else { return }
        editingID = nil
        replyingToID = row.id
    }

    /// «Изменить»: текст сообщения в композер (черновик остаётся в истории).
    func edit(_ row: ChatMessageRow) {
        guard row.canEdit, let original = message(row.id)?.text else { return }
        // Превью нового сообщения к правке не относится: черновик брошен (C-0053).
        clearLinkPreview()
        linkDismissedURL = nil
        messages?.store.setDraft(composerText, for: contactID)
        replyingToID = nil
        editingID = row.id
        composerText = original
        clearMentions()
    }

    /// «Копировать».
    func copy(_ row: ChatMessageRow) {
        guard let text = row.copyText else { return }
        copyToPasteboard(text)
    }

    /// «Удалить»: спросить «у меня / у всех».
    func askDelete(_ row: ChatMessageRow) {
        deleteCandidate = row
    }

    /// «Удалить у меня».
    func deleteForMe(_ row: ChatMessageRow) {
        deleteCandidate = nil
        messages?.deleteForMe(messageID: row.id, contactID: contactID)
    }

    /// «Удалить у всех».
    func deleteForEveryone(_ row: ChatMessageRow) async {
        guard row.canDeleteForEveryone else { return }
        deleteCandidate = nil
        if let failure = await messages?.deleteForEveryone(messageID: row.id, contactID: contactID) { notice = failure.noticeText }
    }

    /// Реакция (та же ещё раз — снять).
    func react(_ row: ChatMessageRow, emoji: String) async {
        guard row.canReact else { return }
        await messages?.react(messageID: row.id, contactID: contactID, emoji: emoji)
    }

    /// Касание пузыря: «не отправлено» — повторить.
    func tap(_ row: ChatMessageRow) async {
        guard row.canRetry else { return }
        await messages?.retry(messageID: row.id, contactID: contactID)
    }

    /// «Отправить ещё раз».
    func retry(_ row: ChatMessageRow) async {
        guard row.canRetry else { return }
        await messages?.retry(messageID: row.id, contactID: contactID)
    }

    /// «Переслать»: лист выбора контакта.
    func forward(_ row: ChatMessageRow) {
        guard row.canReact else { return }
        forwardTarget = row
    }

    /// «Пожаловаться»: лист причин (чужое сообщение группы; ADR-024).
    func askReport(_ row: ChatMessageRow) {
        guard row.canReport else { return }
        reportTarget = row
    }

    /// Причина выбрана: жалоба уходит владельцу и админам группы копией содержимого; итог — в `notice`.
    func report(_ row: ChatMessageRow?, reason: String) async {
        reportTarget = nil
        guard let row = row, let groupID, let groups else { return }
        do {
            try await groups.report(groupID, messageID: row.id, text: row.copyText, reason: reason)
            notice = L10n.Groups.reportSent
        } catch {
            notice = GroupFailure.text(error)
        }
    }

    /// Кому можно переслать: контакты, которым можно писать (кроме этого).
    var forwardCandidates: [ContactRowModel] {
        service.contacts.filter { !$0.blocked && !$0.deleted && $0.id != contactID }
            .map { ContactRowModel(contact: $0, label: service.store.label(for: $0.id)) }
            .sorted { $0.title.localizedCaseInsensitiveCompare($1.title) == .orderedAscending }
    }

    /// Пересылает выбранное сообщение контакту (видимый текст, метка «Переслано»).
    /// `row` — из листа: `dismiss()` обнуляет `forwardTarget` раньше, чем выполнится Task (ERR-0060).
    func forward(_ row: ChatMessageRow? = nil, to targetID: String) async {
        guard let row = row ?? forwardTarget else { return }
        forwardTarget = nil
        // Превью ссылки переезжает вместе с сообщением (C-0053).
        let preview = row.linkPreview
        // Картинка превью без файла на телефоне — пересылается текст с превью, картинки нет (как Android).
        let source = message(row.id)
        let linkImageMissing = source?.attachmentIsLinkImage == true && source?.attachment?.localFile == nil
        // Вложение (Ф9b): копия файла уходит заново, подпись — вместе с ним.
        if !linkImageMissing, let attachment = copiedAttachment(of: row) {
            if let failure = await messages?.send(attachment: attachment, caption: row.copyText ?? "", to: targetID, forwarded: true,
                                                 linkPreview: preview) {
                notice = failure.sendText
            }
            return
        }
        guard let text = row.copyText else { return }
        if let failure = await messages?.send(text: text, to: targetID, forwarded: true, linkPreview: preview) { notice = failure.sendText }
    }

}

/// Одно намерение пузыря.
extension ContactChatViewModel {
    /// Выполняет намерение над сообщением.
    func perform(_ action: ChatMessageAction, on row: ChatMessageRow) async {
        switch action {
        case .tap: await tap(row)
        case .reply: reply(row)
        case .copy: copy(row)
        case .edit: edit(row)
        case .delete: askDelete(row)
        case .retry: await retry(row)
        case .forward: forward(row)
        case .report: askReport(row)
        case .react(let emoji): await react(row, emoji: emoji)
        case .openQuote: if let id = row.replyToID { showMessage(id) }
        case .pin: togglePin(row)
        case .openAttachment: await openAttachment(row)
        case .playVoice: playVoice(row)
        case .voiceSpeed: media?.player.cycleRate()
        }
    }
}
