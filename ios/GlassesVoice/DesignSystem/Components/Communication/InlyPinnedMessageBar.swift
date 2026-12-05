//
//  InlyPinnedMessageBar.swift
//  Inly · Кит / Общение
//
//  Что делает: плашка закреплённых сообщений под шапкой чата: слева полоски позиции (как в Telegram), заголовок
//  и начало текста текущего закрепа; касание — к сообщению. Справа: закреп один — крестик «Открепить», несколько —
//  «Все закреплённые».
//  Зачем: приёмка 15.10 (закреп как в WhatsApp), C-0056 — закрепов несколько (ADR-061).
//  Связи: ContactChatScreen, ContactChatViewModel (pinnedMessages). Аналог Android — InlyPinnedMessageBar.kt.
//

import SwiftUI

/// Плашка закреплённых сообщений.
struct InlyPinnedMessageBar: View {
    /// Заголовок («Закреплённое сообщение» / «Закреплённое 2 из 5»).
    let title: String
    /// Начало текста текущего сообщения.
    let text: String
    /// Подпись крестика («Открепить»).
    let unpinLabel: String
    /// Касание плашки — к сообщению.
    let onTap: () -> Void
    /// Открепить (закреп один).
    let onUnpin: () -> Void
    /// Сколько закреплено.
    var count = 1
    /// Номер текущего (0 — самое новое).
    var position = 0
    /// Подпись кнопки «Все закреплённые».
    var allLabel = ""
    /// Открыть список всех закреплённых (их несколько).
    var onShowAll: () -> Void = {}

    /// Полоски, текст и кнопка справа.
    var body: some View {
        HStack(spacing: InlySpacing.s) {
            Button(action: onTap) {
                HStack(spacing: InlySpacing.s) {
                    InlyPinBars(count: count, position: position)
                        .accessibilityHidden(true)
                    VStack(alignment: .leading, spacing: InlySpacing.xxxs) {
                        Text(title).inlyFont(.captionBold).foregroundStyle(InlyColor.accent)
                        Text(text).inlyFont(.footnote).foregroundStyle(InlyColor.textPrimary).lineLimit(1)
                    }
                    Spacer(minLength: 0)
                }
                .contentShape(Rectangle())
            }
            .buttonStyle(.plain)
            .accessibilityElement(children: .combine)
            if count > 1 {
                InlyIconButton(symbol: InlySymbol.pinnedList, accessibilityLabel: allLabel, style: .muted, action: onShowAll)
            } else {
                InlyIconButton(symbol: InlySymbol.close, accessibilityLabel: unpinLabel, style: .muted, action: onUnpin)
            }
        }
        .padding(.horizontal, InlySpacing.m)
        .padding(.vertical, InlySpacing.xs)
        // Карточка поверх фона экрана: лента под плашкой не просвечивает (приёмка 16.10).
        .background(InlyColor.surfaceCard)
        .background(InlyColor.screenBackground)
    }
}

/// Полоски позиции закрепа: снизу самое новое, выше — старее; текущая закрашена акцентом; видно до четырёх.
struct InlyPinBars: View {
    /// Сколько закреплено.
    let count: Int
    /// Номер текущего (0 — самое новое).
    let position: Int

    /// Сколько полосок видно сразу.
    private static let visible = 4
    /// Высота столбика.
    private static let height: CGFloat = 34
    /// Ширина полоски.
    private static let width: CGFloat = 2
    /// Зазор между полосками.
    private static let gap: CGFloat = 2
    /// Прозрачность не текущих полосок.
    private static let idleOpacity = 0.3

    /// Столбик полосок.
    var body: some View {
        // Сколько полосок и с какого закрепа окно.
        let shown = min(max(count, 1), Self.visible)
        let current = min(max(position, 0), max(count, 1) - 1)
        let first = min(max(current - shown + 1, 0), max(count, 1) - shown)
        let barHeight = (Self.height - Self.gap * CGFloat(shown - 1)) / CGFloat(shown)
        VStack(spacing: Self.gap) {
            ForEach(Array(stride(from: first + shown - 1, through: first, by: -1)), id: \.self) { index in
                Capsule()
                    .fill(InlyColor.accent.opacity(index == current ? 1 : Self.idleOpacity))
                    .frame(width: Self.width, height: barHeight)
            }
        }
        .frame(height: Self.height)
    }
}

#if DEBUG
#Preview("Закреплённое сообщение") {
    VStack(spacing: 0) {
        InlyPinnedMessageBar(title: String("Pinned message"), text: String("Meet at the station at 8"), unpinLabel: String("Unpin"),
                             onTap: {}, onUnpin: {})
        InlyPinnedMessageBar(title: String("Pinned 2 of 5"), text: String("Tickets are in the shared folder"),
                             unpinLabel: String("Unpin"), onTap: {}, onUnpin: {}, count: 5, position: 1, allLabel: String("All pinned"))
    }
    .inlyPreviewCanvas()
}

#Preview("Полоски закрепа") {
    HStack(spacing: InlySpacing.m) {
        InlyPinBars(count: 1, position: 0)
        InlyPinBars(count: 5, position: 2)
    }
    .padding()
    .inlyPreviewCanvas()
}
#endif
