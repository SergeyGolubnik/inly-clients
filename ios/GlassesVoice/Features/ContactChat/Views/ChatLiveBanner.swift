//
//  ChatLiveBanner.swift
//  Inly · Чат с контактом
//
//  Что делает: плашка под шапкой: в этом чате видят мою геопозицию, до какого времени, «Остановить» (C-0118).
//  Зачем: передача всегда видна и прекращается одним касанием (ADR-105).
//  Связи: ContactChatScreen, ChatGeo.
//

import SwiftUI

/// Плашка идущей трансляции.
struct ChatLiveBanner: View {
    /// Когда кончится.
    let until: Date
    /// Остановить.
    let onStop: () -> Void
    /// Крупный шрифт: кнопка встаёт под текстом.
    @Environment(\.dynamicTypeSize) private var typeSize

    /// Значок, срок и кнопка.
    var body: some View {
        let layout = typeSize.isAccessibilitySize
            ? AnyLayout(VStackLayout(alignment: .leading, spacing: InlySpacing.xs))
            : AnyLayout(HStackLayout(spacing: InlySpacing.s))
        layout {
            Label(L10n.Chat.locationBanner(ChatLocationUi.clock(until)), sova: InlySymbol.location)
                .inlyFont(.subheadlineEmphasized)
                .foregroundStyle(InlyColor.textPrimary)
                .frame(maxWidth: .infinity, alignment: .leading)
            Button(action: onStop) { Text(L10n.Chat.locationStop).frame(minHeight: InlySize.borderedIconHeight) }
                .buttonStyle(.inlyDestructive(.compact))
                .accessibilityIdentifier(AccessibilityID.locationStop)
        }
        .padding(.horizontal, InlySpacing.l)
        .padding(.vertical, InlySpacing.xs)
        .background(InlyColor.screenBackground)
    }
}

#if DEBUG
#Preview("Идёт трансляция") {
    ChatLiveBanner(until: Date(timeIntervalSinceNow: 900)) {}.inlyPreviewCanvas()
}
#endif
