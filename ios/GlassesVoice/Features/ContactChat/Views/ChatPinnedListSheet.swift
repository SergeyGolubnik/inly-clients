//
//  ChatPinnedListSheet.swift
//  Inly · Экран контакта · Подвью
//
//  Что делает: лист «Закреплённые сообщения» — все закрепы чата (самые новые сверху): касание строки ведёт
//  к сообщению и закрывает лист, крестик открепляет одно; внизу «Открепить все».
//  Зачем: несколько закрепов у пары, как в Telegram (C-0056, ADR-061).
//  Связи: InlySheetScaffold, ContactChatScreen (pinnedBar), ContactChatViewModel+Pinned.
//

import SwiftUI

/// Лист закреплённых сообщений.
struct ChatPinnedListSheet: View {
    /// Закреплённые: id и начало текста.
    let rows: [(id: String, text: String)]
    /// Выбрано сообщение — к нему в ленте.
    let onSelect: (String) -> Void
    /// Открепить одно.
    let onUnpin: (String) -> Void
    /// Открепить все.
    let onUnpinAll: () -> Void
    /// Закрыть.
    @Environment(\.dismiss) private var dismiss

    /// Список и «Открепить все».
    var body: some View {
        InlySheetScaffold(title: L10n.Chat.pinnedAll, closeTitle: L10n.Common.actionClose, onClose: { dismiss() }) {
            VStack(spacing: InlySpacing.xxs) {
                ForEach(rows, id: \.id) { row in
                    HStack(spacing: InlySpacing.s) {
                        Button {
                            onSelect(row.id)
                            dismiss()
                        } label: {
                            HStack(spacing: InlySpacing.s) {
                                Image(sova: InlySymbol.pinMessage)
                                    .foregroundStyle(InlyColor.accent)
                                    .accessibilityHidden(true)
                                Text(row.text).inlyFont(.body).foregroundStyle(InlyColor.textPrimary).lineLimit(2)
                                Spacer(minLength: 0)
                            }
                            .contentShape(Rectangle())
                        }
                        .buttonStyle(.plain)
                        InlyIconButton(symbol: InlySymbol.close, accessibilityLabel: L10n.Chat.listUnpin, style: .muted) {
                            onUnpin(row.id)
                        }
                    }
                    .padding(.vertical, InlySpacing.xxs)
                }
            }
            .inlyCard()
            Button(L10n.Chat.pinnedUnpinAll) {
                onUnpinAll()
                dismiss()
            }
            .buttonStyle(.inlyDestructive)
        }
        .presentationDetents([.medium, .large])
    }
}

#if DEBUG
#Preview("Закреплённые") {
    ChatPinnedListSheet(rows: [(id: "m2", text: "Tickets are in the shared folder"), (id: "m1", text: "Meet at the station at 8")],
                        onSelect: { _ in }, onUnpin: { _ in }, onUnpinAll: {})
}
#endif
