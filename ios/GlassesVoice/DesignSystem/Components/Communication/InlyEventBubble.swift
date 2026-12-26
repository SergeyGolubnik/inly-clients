//
//  InlyEventBubble.swift
//  Inly · Кит «Sova» · Компоненты · Общение
//
//  Что делает: пузырь события в ленте контакта — символ, заголовок («Исходящий звонок») и подпись («вчера, 21:40 ·
//  3:05»); свои события — справа с заливкой акцента, чужие — слева.
//  Зачем: экран контакта «как в WhatsApp» (владелец 12.10): звонки, а с 2.0-B — сообщения и файлы в одной ленте.
//  Связи: InlyChip, ContactChatScreen; `InlyTone`, `InlyOpacity.bannerFill`, `InlyRadius.banner`.
//

import SwiftUI

/// Пузырь события ленты.
struct InlyEventBubble: View {
    /// Символ события.
    let symbol: String
    /// Заголовок.
    let title: String
    /// Подпись (время, длительность).
    let detail: String

    /// Своё событие (справа).
    var isMine = false
    /// Хвостик у верхнего угла — первый пузырь подряд с этой стороны (16.10).
    var showsTail = true

    /// Направление интерфейса: хвостик своего пузыря — у правого края, при ar/he — у левого.
    @Environment(\.layoutDirection) private var layoutDirection

    /// Контур пузыря.
    private var shape: InlyBubbleShape {
        InlyBubbleShape(edge: isMine ? .trailing : .leading, hasTail: showsTail, rightToLeft: layoutDirection == .rightToLeft)
    }

    /// Пузырь у своего края.
    var body: some View {
        HStack {
            if isMine { Spacer(minLength: InlySpacing.screen) }
            HStack(spacing: InlySpacing.s) {
                Image(sova: symbol)
                    .foregroundStyle(isMine ? InlyColor.accent : InlyColor.textSecondary)
                    .accessibilityHidden(true)
                VStack(alignment: .leading, spacing: InlySpacing.xxxs) {
                    Text(title).inlyFont(.subheadlineEmphasized)
                    Text(detail).inlyFont(.caption).foregroundStyle(InlyColor.textSecondary)
                }
            }
            .padding(InlySpacing.bannerPadding)
            .padding(isMine ? .trailing : .leading, InlySize.bubbleTail)
            .background(isMine ? InlyColor.accent.opacity(InlyOpacity.bannerFill) : InlyColor.surfaceCard, in: shape)
            // Ровный фон под полупрозрачной заливкой: узор переписки не спорит с текстом (C-0124).
            .background(InlyColor.screenBackground, in: shape)
            .inlyContrastStroke(shape)
            if !isMine { Spacer(minLength: InlySpacing.screen) }
        }
        .accessibilityElement(children: .combine)
    }
}

#if DEBUG
#Preview("Событие ленты") {
    VStack(spacing: InlySpacing.s) {
        InlyEventBubble(symbol: InlySymbol.callOutgoing, title: String("Outgoing call"), detail: String("Yesterday, 21:40 · 3:05"),
                        isMine: true)
        InlyEventBubble(symbol: InlySymbol.callIncoming, title: String("Incoming call"), detail: String("Today, 09:12 · 0:48"))
    }
    .inlyPreviewCanvas()
}
#endif
