//
//  InlyContactRow.swift
//  Inly · Кит «Sova» · Компоненты · Общение
//
//  Что делает: строка контакта — аватар-инициалы, имя, подпись вторичным цветом («был(а) недавно», «Гость по ссылке ·
//  дата»), число непрочитанных, значок «@» (меня упомянули в группе, C-0052) и шеврон; вся строка — одна кнопка.
//  Зачем: список «Общения», «Заблокированные» и встроенный контакт «Сова (проверка связи)» выглядят одинаково
//  (план §5 сценарии 5 и 8).
//  Связи: InlyAvatar, InlySymbol.chevronRight; CommunicationContactsSection, BlockedContactsScreen.
//

import SwiftUI
import UIKit

/// Строка контакта.
struct InlyContactRow: View {
    /// Имя (уже локализовано или метка пользователя).
    let title: String
    /// Подпись под именем; `nil` — без неё.
    var subtitle: String?
    /// Инициалы для аватара; пусто — знак Inly.
    var initials: String
    /// Фото профиля собеседника (вместо инициалов); nil — инициалы.
    var avatar: UIImage?
    /// Тон аватара и подписи.
    var tone: InlyTone = .accent
    /// Показывать шеврон перехода.
    var showsChevron = true
    /// Непрочитанных сообщений (2.0-B, Ф9); 0 — без кружка.
    var unread = 0
    /// Чат закреплён — значок булавки у имени (Ф9c).
    var pinned = false
    /// Чат без звука — значок перечёркнутого колокольчика у имени (Ф9c).
    var muted = false
    /// Подпись значков для VoiceOver («Закреплён», «Без звука»); пусто — без подписи.
    var statusLabel = ""
    /// Меня упомянули в непрочитанном группы — значок «@» перед счётчиком (C-0052).
    var mention = false
    /// Касание строки.
    let action: () -> Void

    /// Строка-кнопка.
    var body: some View {
        Button(action: action) {
            HStack(spacing: InlySpacing.m) {
                InlyAvatar(initials: initials, tone: tone, image: avatar)
                VStack(alignment: .leading, spacing: InlySpacing.xxxs) {
                    HStack(spacing: InlySpacing.xxs) {
                        Text(title)
                            .inlyFont(.bodyEmphasized)
                            .foregroundStyle(InlyColor.textPrimary)
                            .lineLimit(1)
                        if muted { statusIcon(InlySymbol.mute) }
                        if pinned { statusIcon(InlySymbol.pin) }
                    }
                    if let subtitle {
                        Text(subtitle)
                            .inlyFont(.footnote)
                            .foregroundStyle(InlyColor.textSecondary)
                            .lineLimit(2)
                    }
                }
                Spacer(minLength: InlySpacing.s)
                if mention { mentionBadge }
                if unread > 0 { InlyUnreadBadge(count: unread) }
                if showsChevron {
                    Image(sova: InlySymbol.chevronRight)
                        .inlyFont(.footnote)
                        .foregroundStyle(InlyColor.textSecondary)
                        .accessibilityHidden(true)
                }
            }
            .padding(.vertical, InlySpacing.xs)
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .accessibilityElement(children: .combine)
        .accessibilityValue(statusLabel)
    }

    /// Маленький значок состояния чата у имени (подпись — в `statusLabel` строки).
    private func statusIcon(_ symbol: String) -> some View {
        Image(sova: symbol)
            .inlyFont(.caption)
            .foregroundStyle(InlyColor.textSecondary)
            .accessibilityHidden(true)
    }

    /// Значок «@»: меня упомянули в непрочитанном группы (C-0052) — капсула акцента, как счётчик непрочитанных.
    private var mentionBadge: some View {
        Text("@")
            .inlyFont(.caption2Bold)
            .foregroundStyle(InlyColor.onAccent)
            .frame(minWidth: InlySize.unreadBadge, minHeight: InlySize.unreadBadge)
            .background(InlyColor.accent, in: Capsule())
            .accessibilityLabel(L10n.Chats.mentionBadge)
    }
}

#if DEBUG
#Preview("Строка контакта") {
    VStack(spacing: InlySpacing.s) {
        InlyContactRow(title: String("Anna Petrova"), subtitle: String("Online recently"), initials: String("AP")) {}
        InlyContactRow(title: String("Mark"), subtitle: String("See you tomorrow!"), initials: String("M"), unread: 3,
                       pinned: true, muted: true) {}
        InlyContactRow(title: String("Sova (connection test)"), subtitle: String("Try a call on your own"), initials: "", tone: .other) {}
        InlyContactRow(title: String("Link guest"), subtitle: String("Oct 11, 14:32 · blocked for 24 h"), initials: String("?"),
                       tone: .warning, showsChevron: false) {}
    }
    .inlyPreviewCanvas()
}
#endif
