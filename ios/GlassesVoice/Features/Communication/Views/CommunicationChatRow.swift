//
//  CommunicationChatRow.swift
//  Inly · Общение · Подвью
//
//  Что делает: строка чата в списке и в «Архиве»: свайп вправо — закрепить, влево — без звука / архив / удалить; те же
//  действия — в меню долгого нажатия; значки «закреплён» и «без звука» у имени.
//  Зачем: 2.0-B, Ф9c — строка чата «как в WhatsApp» (владелец 12.10).
//  Связи: InlySwipeRow, InlyContactRow, CommunicationChatActions, ContactRowModel; CommunicationContactsSection,
//  CommunicationArchiveSection.
//

import SwiftUI

/// Строка чата с действиями.
struct CommunicationChatRow: View {
    /// Строка.
    let row: ContactRowModel
    /// Какая строка списка открыта свайпом.
    @Binding var openSwipeID: String?
    /// Действия чата.
    let actions: CommunicationChatActions
    /// Касание строки — открыть чат.
    let onSelect: (String) -> Void

    /// Строка со свайпом и меню.
    var body: some View {
        InlySwipeRow(id: row.id, openID: $openSwipeID, leading: actions.leading(for: row), trailing: actions.trailing(for: row)) {
            InlyContactRow(title: row.title, subtitle: row.subtitle, initials: row.initials, avatar: row.avatar,
                           // Группа звонить не умеет, но предупреждающий тон — только у заблокированных и удалённых (C-0051).
                           tone: row.canCall || row.isGroup ? .accent : .warning, unread: row.unread, pinned: row.pinned, muted: row.muted,
                           statusLabel: row.statusLabel, mention: row.hasMention) { onSelect(row.id) }
                .padding(.horizontal, InlySpacing.listRowHorizontal)
                .padding(.vertical, InlySpacing.xxs)
        }
        .contextMenu {
            ForEach(actions.leading(for: row) + actions.trailing(for: row)) { item in
                Button(role: item.role == .destructive ? .destructive : nil, action: item.action) {
                    Label(item.title, sova: item.symbol)
                }
            }
        }
    }
}

#if DEBUG
#Preview("Строка чата") {
    // Открытая строка превью.
    @Previewable @State var open: String?
    VStack(spacing: 0) {
        ForEach(CommunicationPreviewData.contactRows.prefix(2)) { row in
            CommunicationChatRow(row: row, openSwipeID: $open,
                                 actions: CommunicationChatActions(pin: { _ in }, mute: { _ in }, archive: { _ in }, delete: { _ in }),
                                 onSelect: { _ in })
        }
    }
    .inlyCard(.list)
    .inlyPreviewCanvas()
}
#endif
