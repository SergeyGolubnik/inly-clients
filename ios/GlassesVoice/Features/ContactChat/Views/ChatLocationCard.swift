//
//  ChatLocationCard.swift
//  Inly · Чат с контактом
//
//  Что делает: карточка геопозиции в ленте (C-0118): значок, срок и свежесть, «Показать на карте».
//  Зачем: видно, чья точка и насколько свежа; карта загружается только по касанию (ADR-106).
//  Связи: ChatMessageView, ChatCardFrame, ChatLocationUi, ChatLocationViewer.
//

import SwiftUI

/// Карточка геопозиции.
struct ChatLocationCard: View {
    /// Строка ленты.
    let row: ChatMessageRow
    /// Геопозиция.
    let location: ChatLocationUi
    /// Намерение.
    let onAction: (ChatMessageAction) -> Void

    /// Значок, заголовок, подписи, кнопка и статус.
    var body: some View {
        ChatCardFrame(row: row, onAction: onAction) {
            VStack(alignment: .leading, spacing: InlySpacing.s) {
                // Карты здесь нет: её поставщик узнаёт место только по нажатию человека (ADR-106).
                HStack(spacing: InlySpacing.m) {
                    ChatCardIcon(symbol: location.isLive ? InlySymbol.location : InlySymbol.places)
                        .opacity(location.ended ? InlyOpacity.partial : 1)
                    Text(location.title)
                        .inlyFont(.headline)
                        .foregroundStyle(InlyColor.textPrimary)
                        .fixedSize(horizontal: false, vertical: true)
                }
                ForEach(location.details, id: \.self) { line in
                    Text(line).inlyFont(.callout).foregroundStyle(InlyColor.textSecondary)
                        .fixedSize(horizontal: false, vertical: true)
                }
                HStack(spacing: InlySpacing.xxs) {
                    if row.disappearing { Image(sova: ChatMessageRow.timerSymbol).accessibilityHidden(true) }
                    Text(row.meta)
                }
                .inlyFont(.caption)
                .foregroundStyle(InlyColor.textSecondary)
            }
            .accessibilityElement(children: .combine)
            if location.hasPoint {
                ChatLargeButton(title: L10n.Chat.locationShow, symbol: InlySymbol.directions) { onAction(.showLocation) }
                    .accessibilityIdentifier(AccessibilityID.locationShow)
            }
            ChatCardStatus(row: row, onAction: onAction)
        }
    }
}

#if DEBUG
#Preview("Геопозиция") {
    let place = ChatLocation(latitude: 52.51627, longitude: 13.3777, accuracy: 12, at: Date(), liveSeconds: 900,
                             until: Date(timeIntervalSinceNow: 900))
    let message = ChatMessage(id: "1", contactID: "c", outgoing: false, text: "📍", createdAt: Date(), location: place)
    let row = ChatMessageRow(message: message, peerName: String("Anna"), replied: nil)
    return VStack {
        if let location = row.location { ChatLocationCard(row: row, location: location) { _ in } }
    }
    .inlyPreviewCanvas()
}
#endif
