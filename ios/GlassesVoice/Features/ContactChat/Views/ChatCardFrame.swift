//
//  ChatCardFrame.swift
//  Inly · Чат с контактом
//
//  Что делает: общая рамка карточек отметки и геопозиции, крупный значок, статус словами и крупная кнопка.
//  Зачем: карточки выглядят одинаково и читаются крупным шрифтом (C-0121, C-0118).
//  Связи: ChatArrivalCard, ChatLocationCard, ChatArrivalSheet, ChatLocationSheet.
//

import SwiftUI

/// Рамка карточки: своя — у правого края с заливкой акцента, чужая — у левого.
struct ChatCardFrame<Content: View>: View {
    /// Строка ленты.
    let row: ChatMessageRow
    /// Намерение.
    let onAction: (ChatMessageAction) -> Void
    /// Содержимое карточки.
    @ViewBuilder let content: Content
    /// Самый крупный шрифт: карточка во всю ширину ленты.
    @Environment(\.dynamicTypeSize) private var typeSize

    /// Карточка у своего края ленты.
    var body: some View {
        HStack(spacing: 0) {
            if row.isMine, !typeSize.isAccessibilitySize { Spacer(minLength: InlySpacing.screenPadding) }
            VStack(alignment: .leading, spacing: InlySpacing.s) {
                if let sender = row.senderName {
                    Text(sender).inlyFont(.captionBold).foregroundStyle(InlyColor.accent)
                }
                if let quote = row.quoteText { quoted(quote) }
                content
                if let reaction = row.reaction { Text(reaction).inlyFont(.body) }
            }
            .padding(InlySpacing.l)
            .frame(maxWidth: typeSize.isAccessibilitySize ? .infinity : InlySize.illustrationCanvas, alignment: .leading)
            .background(fill, in: shape)
            // Ровный фон под полупрозрачной заливкой: узор переписки не спорит с текстом (C-0124).
            .background(InlyColor.screenBackground, in: shape)
            .overlay(shape.stroke(InlyColor.surfaceCardStroke))
            .contentShape(.contextMenuPreview, shape)
            if !row.isMine, !typeSize.isAccessibilitySize { Spacer(minLength: InlySpacing.screenPadding) }
        }
    }

    /// Скругление карточки.
    private var shape: RoundedRectangle { RoundedRectangle(cornerRadius: InlyRadius.card) }

    /// Заливка: подсвеченная, своя и чужая различаются.
    private var fill: Color {
        if row.highlighted { return InlyColor.accent.opacity(InlyOpacity.chipFill * 2) }
        return row.isMine ? InlyColor.accent.opacity(InlyOpacity.bannerFill) : InlyColor.surfaceCard
    }

    /// Цитата ответа над карточкой.
    private func quoted(_ text: String) -> some View {
        HStack(spacing: InlySpacing.xs) {
            Rectangle().fill(InlyColor.accent).frame(width: InlySize.quoteBar)
            VStack(alignment: .leading, spacing: InlySpacing.xxxs) {
                if let title = row.quoteTitle { Text(title).inlyFont(.captionBold).foregroundStyle(InlyColor.accent) }
                Text(text).inlyFont(.caption).foregroundStyle(InlyColor.textSecondary).lineLimit(2)
            }
        }
        .fixedSize(horizontal: false, vertical: true)
        .onTapGesture { if row.replyToID != nil { onAction(.openQuote) } }
    }
}

/// Крупный значок карточки в круге акцента.
struct ChatCardIcon: View {
    /// Имя SF Symbol.
    let symbol: String

    /// Круг со значком; смысл несёт текст рядом.
    var body: some View {
        Image(sova: symbol)
            .inlyFont(.screenTitle)
            // Круг не растёт со шрифтом — значок тоже: крупной становится фраза.
            .dynamicTypeSize(...DynamicTypeSize.large)
            .foregroundStyle(InlyColor.onAccent)
            .frame(width: InlySize.markHeader, height: InlySize.markHeader)
            .background(InlyColor.accent, in: Circle())
            .accessibilityHidden(true)
    }
}

/// Доставка словами и значком; у чужого сообщения её нет. Отказ — кнопка повтора.
struct ChatCardStatus: View {
    /// Строка ленты.
    let row: ChatMessageRow
    /// Намерение.
    let onAction: (ChatMessageAction) -> Void

    /// Подпись статуса.
    var body: some View {
        if let text = row.footnote {
            if row.canRetry {
                Button { onAction(.retry) } label: { label(text).frame(minHeight: InlySize.minTapHeight) }
                    .buttonStyle(.plain)
            } else {
                label(text)
            }
        }
    }

    /// Значок и слова.
    private func label(_ text: String) -> some View {
        HStack(alignment: .firstTextBaseline, spacing: InlySpacing.xs) {
            if let symbol = row.statusSymbol {
                Image(sova: symbol)
                    .foregroundStyle(row.statusHighlighted ? InlyColor.accent : InlyColor.textSecondary)
                    .accessibilityHidden(true)
            }
            Text(text).foregroundStyle(row.footnoteIsError ? InlyColor.warning : InlyColor.textSecondary)
        }
        .inlyFont(.callout)
        .contentShape(Rectangle())
    }
}

/// Крупная кнопка листа: подпись переносится, а не обрезается.
struct ChatLargeButton: View {
    /// Подпись.
    let title: String
    /// Имя SF Symbol; nil — без значка.
    var symbol: String?
    /// Главная кнопка.
    var primary = false
    /// Действие.
    let action: () -> Void

    /// Кнопка во всю ширину.
    var body: some View {
        if primary {
            Button(action: action) { label }.buttonStyle(.inlyPrimary)
        } else {
            Button(action: action) { label }.buttonStyle(.inlySecondary(fullWidth: true))
        }
    }

    /// Значок и подпись.
    private var label: some View {
        HStack(spacing: InlySpacing.s) {
            if let symbol { Image(sova: symbol).accessibilityHidden(true) }
            Text(title).multilineTextAlignment(.center).fixedSize(horizontal: false, vertical: true)
        }
        .inlyFont(.headline)
        .frame(minHeight: InlySize.minTapHeight)
    }
}

#if DEBUG
#Preview("Кнопки листа") {
    VStack {
        ChatCardIcon(symbol: InlySymbol.home)
        ChatLargeButton(title: String("I’m home"), symbol: InlySymbol.home, primary: true) {}
        ChatLargeButton(title: String("Cancel")) {}
    }
    .inlyPreviewCanvas()
}
#endif
