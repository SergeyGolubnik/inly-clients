//
//  ContactRowModel.swift
//  Inly · Общение · Отображение
//
//  Что делает: данные одной строки списка чатов для `InlyContactRow`: имя (метка или «Контакт Inly»), подпись —
//  последнее событие («Исходящий звонок · 12 окт., 21:40»), иначе «был(а) недавно», «давно не в сети», «удалил свои
//  данные», «заблокирован»; инициалы и время последнего события для сортировки (как в WhatsApp, 12.10).
//  Зачем: вью получает готовые строки, а форматирование и правила «давно» — здесь (ADR-0009: текст — в Presentation).
//  Связи: ContactRecord, ContactsStore (метка), CommunicationViewModel, CommunicationContactsSection.
//

import Foundation
import UIKit

/// Строка контакта.
struct ContactRowModel: Identifiable, Equatable {
    /// Id контакта.
    let id: String
    /// Имя.
    let title: String
    /// Подпись под именем.
    let subtitle: String?
    /// Инициалы.
    let initials: String
    /// Фото профиля собеседника (план 2026-10-15-user-avatar); nil — инициалы.
    var avatar: UIImage?
    /// Звонить можно (не заблокирован, не удалил данные).
    let canCall: Bool
    /// Время последнего события (звонка или сообщения) — для сортировки списка; `nil` — событий не было.
    let lastActivity: Date?
    /// Непрочитанных сообщений (2.0-B, Ф9).
    var unread = 0
    /// Когда чат закреплён (Ф9c); nil — не закреплён.
    var pinnedAt: Date?
    /// Чат без звука (Ф9c, сервер не шлёт пуш).
    var muted = false
    /// Чат в архиве (Ф9c).
    var archived = false
    /// Чат группы (C-0051): строки групп — без звонка, без «Удалить чат».
    var isGroup = false
    /// У группы непрочитанное упоминание меня (C-0052): значок «@» у счётчика непрочитанных.
    var hasMention = false

    /// Чат закреплён.
    var pinned: Bool { pinnedAt != nil }

    /// Подпись значков для VoiceOver: «Закреплён, Без звука»; пусто — без значков.
    var statusLabel: String {
        [pinned ? L10n.Chat.listPinned : nil, muted ? L10n.Chat.listMuted : nil].compactMap { $0 }.joined(separator: ", ")
    }

    /// «Давно не в сети» — дольше этого (план §5 сценарий 4: 14 дней).
    static let staleAfter: TimeInterval = 14 * 24 * 3600

    /// Строка контакта по записи сервера, локальной метке, последнему звонку и (2.0-B) последнему сообщению с ним:
    /// подпись — «печатает…», «Черновик: …», превью сообщения или звонок, что свежее.
    init(contact: ContactRecord, label: String?, lastCall: RecentCall? = nil, lastMessage: ChatMessage? = nil, unread: Int = 0,
         typing: Bool = false, draft: String? = nil, pinnedAt: Date? = nil, archived: Bool = false, now: Date = Date()) {
        id = contact.id
        // Имя: метка пользователя или запасное.
        let name = label ?? L10n.Communication.contactUnnamed
        title = name
        initials = label.map(InlyAvatar.initials(of:)) ?? ""
        canCall = !contact.blocked && !contact.deleted
        // Свежее событие: звонок или сообщение.
        let callDate = lastCall?.createdAt ?? contact.lastCallAt
        let messageIsNewer = lastMessage.map { message in callDate.map { message.createdAt >= $0 } ?? true } ?? false
        lastActivity = messageIsNewer ? lastMessage?.createdAt : callDate
        self.unread = unread
        self.pinnedAt = pinnedAt
        self.archived = archived
        muted = contact.muted
        if contact.deleted {
            subtitle = L10n.Communication.contactDeleted
        } else if contact.blocked {
            subtitle = L10n.Communication.contactBlocked
        } else if typing {
            subtitle = L10n.Chat.headerTyping
        } else if let draft, !draft.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
            // Неотправленный текст важнее последнего сообщения (C-0046).
            subtitle = L10n.Chat.previewDraft(ChatMessageRow.snippet(draft))
        } else if messageIsNewer, let lastMessage, let preview = Self.lastMessageText(lastMessage) {
            subtitle = preview
        } else if let lastCall, let when = lastCall.createdAt {
            // Последний звонок: направление и время.
            let kind = lastCall.outgoing ? L10n.Communication.chatCallOutgoing : L10n.Communication.chatCallIncoming
            subtitle = L10n.Communication.recentDetail(kind, when.shortStamp())
        } else if let seen = contact.peerLastSeenAt {
            subtitle = now.timeIntervalSince(seen) > Self.staleAfter ? L10n.Communication.contactSeenLongAgo : L10n.Communication.contactSeenRecently
        } else {
            subtitle = nil
        }
    }

    /// Превью сообщения в строке чата: «Вы: …» для своего, «Сообщение удалено»; nil — текста на этом телефоне нет
    /// (например, после переустановки), строка показывает звонок или «был в сети» (C-0028).
    /// Строка таймера исчезающих (C-0068) — её текст без «Вы: ».
    static func lastMessageText(_ message: ChatMessage) -> String? {
        if message.isService { return DisappearTimer.serviceText(message, name: nil) }
        if message.deleted { return L10n.Chat.messageDeleted }
        // Стикер (C-0072): «Стикер 👋».
        if let sticker = message.displaySticker {
            let snippet = L10n.Chat.previewSticker(sticker.emoji)
            return message.outgoing ? L10n.Chat.previewYou(snippet) : snippet
        }
        guard let text = message.displayText ?? message.attachment?.kindTitle else { return nil }
        let snippet = ChatMessageRow.snippet(text)
        return message.outgoing ? L10n.Chat.previewYou(snippet) : snippet
    }

    /// Строка чата группы (C-0051): ключ `g:<id>`, название и инициалы из названия, подпись — «Идёт звонок», «печатает…»,
    /// «Черновик: …», превью последнего сообщения, иначе «N участников»; звонить и удалять чат у группы нельзя.
    /// `hasMention` — меня упомянули в непрочитанном (C-0052); `lastPostAt` — последний пост канала (C-0076).
    init(group: ChatGroup, lastMessage: ChatMessage? = nil, unread: Int = 0, typing: Bool = false, draft: String? = nil,
         pinnedAt: Date? = nil, archived: Bool = false, hasMention: Bool = false, lastPostAt: Date? = nil,
         callParticipants: Int? = nil) {
        id = GroupChat.key(group.id)
        title = group.title
        initials = InlyAvatar.initials(of: group.title)
        canCall = false
        // Канал: посты живут в ленте канала, не в сообщениях — свежесть по последнему посту (C-0076).
        lastActivity = [lastMessage?.createdAt, lastPostAt].compactMap { $0 }.max()
        self.unread = unread
        self.pinnedAt = pinnedAt
        self.archived = archived
        self.hasMention = hasMention
        muted = group.muted
        isGroup = true
        if !group.isChannel, let callParticipants {
            subtitle = L10n.GroupCall.banner(callParticipants)
        } else if typing {
            subtitle = L10n.Chat.headerTyping
        } else if let draft, !draft.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
            subtitle = L10n.Chat.previewDraft(ChatMessageRow.snippet(draft))
        } else if let lastMessage, let preview = Self.lastMessageText(lastMessage) {
            subtitle = preview
        } else if group.isChannel {
            subtitle = L10n.Channels.listSubtitle(ChannelViewModel.formatSubscribers(group.subscriberCount))
        } else {
            subtitle = L10n.Groups.memberCount(group.memberCount)
        }
    }
}

/// Фото профиля в строке (план 2026-10-15-user-avatar).
extension ContactRowModel {
    /// Та же строка с фото собеседника.
    func withAvatar(_ image: UIImage?) -> ContactRowModel {
        var row = self
        row.avatar = image
        return row
    }
}
