//
//  ChatForwardSheet.swift
//  Inly · Экран контакта · Подвью
//
//  Что делает: лист «Переслать» — список контактов, которым можно писать; касание отправляет сообщение с меткой
//  «Переслано» и закрывает лист; без контактов — подсказка.
//  Зачем: 2.0-B, Ф9 — «переслать» как в WhatsApp (владелец 12.10); групп нет — один получатель.
//  Связи: InlySheetScaffold, InlyContactRow, ContactRowModel, ContactChatScreen.
//

import SwiftUI

/// Лист «Переслать».
struct ChatForwardSheet: View {
    /// Кому можно переслать.
    let rows: [ContactRowModel]
    /// Выбран контакт.
    let onSelect: (String) -> Void
    /// Закрыть.
    @Environment(\.dismiss) private var dismiss

    /// Список контактов.
    var body: some View {
        InlySheetScaffold(title: L10n.Chat.forwardTitle, closeTitle: L10n.Common.actionClose, onClose: { dismiss() }) {
            if rows.isEmpty {
                InlyHintText(text: L10n.Chat.forwardEmpty, alignment: .center)
            } else {
                VStack(spacing: InlySpacing.xxs) {
                    ForEach(rows) { row in
                        InlyContactRow(title: row.title, subtitle: nil, initials: row.initials) {
                            onSelect(row.id)
                            dismiss()
                        }
                    }
                }
                .inlyCard()
            }
        }
        .presentationDetents([.medium, .large])
    }
}

#if DEBUG
#Preview("Переслать") {
    ChatForwardSheet(rows: CommunicationPreviewData.contactRows) { _ in }
}
#endif
