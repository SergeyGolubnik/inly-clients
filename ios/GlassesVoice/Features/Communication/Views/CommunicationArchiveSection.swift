//
//  CommunicationArchiveSection.swift
//  Inly · Общение · Подвью
//
//  Что делает: карточка «Архив» под чатами: заголовок с числом чатов раскрывает и сворачивает их; строки — те же, что
//  в списке (свайп «Из архива», без звука, удалить).
//  Зачем: 2.0-B, Ф9c — архив «как в WhatsApp» (владелец 12.10): убранные чаты не мешают, но под рукой.
//  Связи: CommunicationChatRow, CommunicationChatActions, ContactRowModel, CommunicationScreen.
//

import SwiftUI

/// Раздел «Архив».
struct CommunicationArchiveSection: View {
    /// Чаты в архиве.
    let rows: [ContactRowModel]
    /// Раздел раскрыт.
    @Binding var isExpanded: Bool
    /// Какая строка открыта свайпом.
    @Binding var openSwipeID: String?
    /// Действия чата.
    let actions: CommunicationChatActions
    /// Касание чата.
    let onSelect: (String) -> Void

    /// Заголовок-переключатель и строки.
    var body: some View {
        VStack(spacing: 0) {
            Button {
                withAnimation(.snappy) { isExpanded.toggle() }
            } label: {
                HStack(spacing: InlySpacing.m) {
                    Label(L10n.Chat.listArchiveTitle, sova: InlySymbol.archive)
                        .inlyFont(.bodyEmphasized)
                        .foregroundStyle(InlyColor.textPrimary)
                    Spacer(minLength: InlySpacing.s)
                    InlyChip(title: String(rows.count), tone: .other)
                    Image(sova: isExpanded ? InlySymbol.minimize : InlySymbol.chevronRight)
                        .inlyFont(.footnote)
                        .foregroundStyle(InlyColor.textSecondary)
                        .accessibilityHidden(true)
                }
                .padding(.horizontal, InlySpacing.listRowHorizontal)
                .padding(.vertical, InlySpacing.m)
                .contentShape(Rectangle())
            }
            .buttonStyle(.plain)
            if isExpanded {
                ForEach(rows) { row in
                    Divider().padding(.leading, InlySpacing.listDividerInset)
                    CommunicationChatRow(row: row, openSwipeID: $openSwipeID, actions: actions, onSelect: onSelect)
                }
            }
        }
        .inlyCard(.list)
    }
}

#if DEBUG
#Preview("Общение: архив") {
    // Раскрыт ли архив в превью.
    @Previewable @State var expanded = true
    // Открытая строка превью.
    @Previewable @State var open: String?
    CommunicationArchiveSection(rows: Array(CommunicationPreviewData.contactRows.prefix(2)), isExpanded: $expanded, openSwipeID: $open,
                                actions: CommunicationChatActions(pin: { _ in }, mute: { _ in }, archive: { _ in }, delete: { _ in }),
                                onSelect: { _ in })
        .inlyPreviewCanvas()
}
#endif
