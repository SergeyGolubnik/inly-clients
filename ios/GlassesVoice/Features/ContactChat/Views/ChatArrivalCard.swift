//
//  ChatArrivalCard.swift
//  Inly · Чат с контактом
//
//  Что делает: карточка отметки «Я дома» / «Я доехал(а)» в ленте (C-0121): значок, крупная фраза, время, статус.
//  Зачем: пожилым и родственникам видно главное без чтения строки текста (ADR-104).
//  Связи: ChatMessageView, ChatCardFrame, ChatArrivalUi.
//

import SwiftUI

/// Карточка отметки.
struct ChatArrivalCard: View {
    /// Строка ленты.
    let row: ChatMessageRow
    /// Отметка.
    let arrival: ChatArrivalUi
    /// Намерение.
    let onAction: (ChatMessageAction) -> Void
    /// Крупный шрифт: значок встаёт над фразой.
    @Environment(\.dynamicTypeSize) private var typeSize

    /// Значок, фраза, время и статус.
    var body: some View {
        ChatCardFrame(row: row, onAction: onAction) {
            let layout = typeSize.isAccessibilitySize
                ? AnyLayout(VStackLayout(alignment: .leading, spacing: InlySpacing.s))
                : AnyLayout(HStackLayout(spacing: InlySpacing.m))
            layout {
                ChatCardIcon(symbol: arrival.symbol)
                VStack(alignment: .leading, spacing: InlySpacing.xxs) {
                    Text(arrival.phrase)
                        .inlyFont(.screenTitle)
                        .foregroundStyle(InlyColor.textPrimary)
                        .fixedSize(horizontal: false, vertical: true)
                    HStack(spacing: InlySpacing.xxs) {
                        if row.disappearing { Image(sova: ChatMessageRow.timerSymbol).accessibilityHidden(true) }
                        Text(arrival.time).fixedSize(horizontal: false, vertical: true)
                    }
                    .inlyFont(.headline)
                    .foregroundStyle(InlyColor.textSecondary)
                }
            }
            ChatCardStatus(row: row, onAction: onAction)
        }
        .accessibilityElement(children: .combine)
    }
}

#if DEBUG
#Preview("Отметка") {
    let mark = ArrivalMark.at(.home, phrase: String("I’m home"), date: Date())
    let mine = ChatMessage(id: "1", contactID: "c", outgoing: true, text: "…", createdAt: Date(), readAt: Date(), arrivalMark: mark)
    let row = ChatMessageRow(message: mine, peerName: String("Anna"), replied: nil)
    return VStack {
        if let arrival = row.arrival { ChatArrivalCard(row: row, arrival: arrival) { _ in } }
    }
    .inlyPreviewCanvas()
}
#endif
