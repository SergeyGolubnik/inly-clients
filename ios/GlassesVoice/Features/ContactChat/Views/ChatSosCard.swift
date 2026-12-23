//
//  ChatSosCard.swift
//  Inly · Чат с контактом
//
//  Что делает: карточка SOS и отбоя вместо текста (C-0117).
//  Зачем: просьбу о помощи видно сразу, а отменённая не пугает.
//  Связи: ChatMessageView, ChatCardFrame, ChatSosUi.
//

import SwiftUI

/// Карточка SOS.
struct ChatSosCard: View {
    /// Строка ленты.
    let row: ChatMessageRow
    /// SOS.
    let sos: ChatSosUi
    /// Намерение.
    let onAction: (ChatMessageAction) -> Void

    /// Красным — только SOS, который ещё в силе.
    var body: some View {
        ChatCardFrame(row: row, onAction: onAction) {
            if sos.kind == .on {
                Text(L10n.Sos.title).inlyFont(.screenTitle).foregroundStyle(sos.ended ? InlyColor.textSecondary : InlyColor.error)
            }
            Text(sos.kind == .on ? L10n.Sos.cardOn : L10n.Sos.cardOff)
                .inlyFont(.pageTitle)
                .foregroundStyle(sos.ended ? InlyColor.textSecondary : InlyColor.textPrimary)
                .fixedSize(horizontal: false, vertical: true)
            if sos.ended { Text(L10n.Sos.cardEnded).inlyFont(.headline).foregroundStyle(InlyColor.textPrimary) }
            HStack(spacing: InlySpacing.xxs) {
                if row.disappearing { Image(sova: ChatMessageRow.timerSymbol).accessibilityHidden(true) }
                Text(sos.time).fixedSize(horizontal: false, vertical: true)
            }
            .inlyFont(.headline)
            .foregroundStyle(InlyColor.textSecondary)
            ChatCardStatus(row: row, onAction: onAction)
        }
        .accessibilityElement(children: .combine)
    }
}

#if DEBUG
#Preview("SOS") {
    let mark = SosMark.at(.on, id: UUID().uuidString, date: Date())
    let message = ChatMessage(id: "1", contactID: "c", outgoing: false, text: "…", createdAt: Date(), sos: mark)
    let row = ChatMessageRow(message: message, peerName: String("Anna"), replied: nil)
    return VStack {
        if let sos = row.sos { ChatSosCard(row: row, sos: sos) { _ in } }
    }
    .inlyPreviewCanvas()
}
#endif
