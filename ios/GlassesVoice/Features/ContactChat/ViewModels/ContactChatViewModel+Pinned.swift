//
//  ContactChatViewModel+Pinned.swift
//  Inly · Экран контакта · Модель
//
//  Что делает: закреплённые сообщения чата (несколько, общие с собеседником — сервер, C-0056 / ADR-061; копия —
//  ContactsStore), «Открепить все» и переход к сообщению в ленте с подсветкой (касание цитаты, плашки закрепа).
//  Зачем: приёмка 15.10 (владелец): «при тапе на отвеченное возвращаешься к сообщению в истории чата, закрепить
//  сообщение» — как в WhatsApp.
//  Связи: ContactChatViewModel (scrollRequest, highlightedMessageID), ContactsStore (pinnedMessages), InlyPinnedMessageBar.
//

import Foundation

/// Закреп и переход к сообщению.
extension ContactChatViewModel {
    /// Сколько держать подсветку сообщения после перехода (мс).
    static var highlightDuration: Int { 2000 }

    /// Закреплённые сообщения: id и начало текста, самые новые по ленте первыми; удалённые и стёртые из истории — нет.
    var pinnedMessages: [(id: String, text: String)] {
        (service.store.pinnedMessages[contactID] ?? [])
            .compactMap { id in messages?.store.message(id: id, contactID: contactID) }
            .filter { !$0.deleted && !$0.isUnsent }
            .sorted { $0.createdAt > $1.createdAt }
            .map { ($0.id, Self.pinSnippet($0)) }
    }

    /// Текст закрепа: начало текста; без текста — имя вложения, иначе «не удалось расшифровать» (пустой конверт).
    static func pinSnippet(_ message: ChatMessage) -> String {
        let text = ChatMessageRow.snippet(message.displayText ?? message.text ?? "")
        if !text.isEmpty { return text }
        if let name = message.attachment?.name, !name.isEmpty { return name }
        return L10n.Chat.messageUnreadable
    }

    /// Сообщение закреплено.
    func isPinned(_ messageID: String) -> Bool { service.store.pinnedMessages[contactID]?.contains(messageID) == true }

    /// Закрепить сообщение (прежние закрепы остаются) или открепить его же; в группе — только владелец и админы.
    func togglePin(_ row: ChatMessageRow) {
        guard row.canPin else { return }
        // Новое состояние закрепа.
        let pinned = !isPinned(row.id)
        service.store.setPinnedMessage(row.id, pinned: pinned, for: contactID)
        Task { await messages?.pin(messageID: row.id, pinned: pinned) }
    }

    /// Открепить одно (крестик плашки, строка листа закреплённых).
    func unpin(_ messageID: String) {
        guard isPinned(messageID) else { return }
        service.store.setPinnedMessage(messageID, pinned: false, for: contactID)
        Task { await messages?.pin(messageID: messageID, pinned: false) }
    }

    /// «Открепить все»: сразу на iPhone, на сервере — по одному (отдельного маршрута нет, ADR-061).
    func unpinAll() {
        // Закреплённые сейчас.
        let ids = service.store.pinnedMessages[contactID] ?? []
        service.store.clearPinnedMessages(for: contactID)
        Task { for id in ids { await messages?.pin(messageID: id, pinned: false) } }
    }

    /// К сообщению в ленте: прокрутка в середину экрана и подсветка на `highlightDuration`.
    func showMessage(_ messageID: String) {
        guard messages?.store.message(id: messageID, contactID: contactID) != nil else {
            AppLog.shared.note(.talk, "чат: сообщения для перехода нет в истории")
            return
        }
        AppLog.shared.note(.talk, "чат: переход к сообщению")
        if isSearching { closeSearch() }
        scrollRequest = ChatTimelineEntry.messageEntryID(messageID)
        highlightedMessageID = messageID
        Task { @MainActor [weak self] in
            try? await Task.sleep(for: .milliseconds(Self.highlightDuration))
            if self?.highlightedMessageID == messageID { self?.highlightedMessageID = nil }
        }
    }
}
