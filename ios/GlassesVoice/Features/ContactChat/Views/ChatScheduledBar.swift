//
//  ChatScheduledBar.swift
//  Inly · Экран контакта · Подвью
//
//  Что делает: плашка над полем ввода «Запланировано: N» со значком календаря; касание открывает список отложенных.
//  Зачем: отложенные сообщения не стоят в ленте (ADR-076 п.7) — их число видно над полем, иначе о них забывают,
//  а отправить раньше срока или удалить можно только из списка.
//  Связи: ContactChatScreen (низ экрана), ContactChatViewModel.scheduled; InlyColor, InlySpacing, InlySize, InlySymbol;
//  аналог на Android — ChatScheduledBar.kt.
//

import SwiftUI

/// Плашка отложенных: значок, «Запланировано: N»; касание — лист списка.
struct ChatScheduledBar: View {
    /// Сколько отложенных в чате.
    let count: Int
    /// Касание — лист списка.
    let onTap: () -> Void

    /// Строка плашки.
    var body: some View {
        Button(action: onTap) {
            HStack(spacing: InlySpacing.s) {
                Image(sova: InlySymbol.calendar)
                    .inlyFont(.footnote)
                    .foregroundStyle(InlyColor.accent)
                    .accessibilityHidden(true)
                Text(L10n.Chat.scheduledBar(count))
                    .inlyFont(.subheadline)
                    .foregroundStyle(InlyColor.textPrimary)
                    .lineLimit(1)
                Spacer(minLength: 0)
            }
            .frame(maxWidth: .infinity, minHeight: InlySize.minTapHeight, alignment: .leading)
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .accessibilityAddTraits(.isButton)
    }
}

#if DEBUG
#Preview("Запланировано") {
    VStack(spacing: InlySpacing.s) {
        ChatScheduledBar(count: 1) {}
        ChatScheduledBar(count: 3) {}
    }
    .inlyPreviewCanvas()
}
#endif
