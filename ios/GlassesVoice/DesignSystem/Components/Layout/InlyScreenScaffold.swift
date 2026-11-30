//
//  InlyScreenScaffold.swift
//  Inly · Кит «Sova» · Компоненты (iOS) · Раскладка
//
//  Что делает: каркас экрана вкладки — ScrollView, столбец слева с промежутком секций, отступ 24, читаемая ширина,
//  мягкий край прокрутки сверху (`.inlySoftTopEdge()`, iOS 26) и фон экрана.
//  Зачем: «Разговор» и «Перевод» собраны одинаково; экран описывает только содержимое (ADR-0009).
//  Связи: `InlySpacing`, `.inlyReadableWidth()`, `InlyColor.screenBackground`; «Разговор», «Перевод» (фаза 4).
//

import SwiftUI

/// Каркас экрана вкладки.
struct InlyScreenScaffold<Content: View>: View {
    /// Промежуток между секциями (24 у «Разговора», 20 у «Перевода»).
    let spacing: CGFloat
    /// Поля столбца слева и справа (по всему приложению 5 pt — владелец 15.10).
    var horizontalPadding: CGFloat = InlySpacing.screenSide
    /// Содержимое столбца.
    let content: Content

    /// Каркас с промежутком секций `spacing`.
    init(spacing: CGFloat = InlySpacing.screen, horizontalPadding: CGFloat = InlySpacing.screenSide,
         @ViewBuilder content: () -> Content) {
        self.spacing = spacing
        self.horizontalPadding = horizontalPadding
        self.content = content()
    }

    /// Прокручиваемый столбец на фоне экрана.
    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: spacing) {
                content
            }
            .padding(.vertical, InlySpacing.screenPadding)
            .inlyReadableWidth()
        }
        // Поля — своей прокрутке (не складываются с полями корня вкладок).
        .contentMargins(.horizontal, horizontalPadding, for: .scrollContent)
        // iOS 26: строка состояния не ложится прямо на прокрученный текст (аудит 19.09); ниже 26 — обычный край.
        .inlySoftTopEdge()
        .inlyBackdrop()
    }
}

#if DEBUG
#Preview("Каркас экрана") {
    InlyScreenScaffold {
        InlyHeroTitle(String("Conversation"), subtitle: String("Talk to the owl through any headset."))
        Text(verbatim: "Card").frame(maxWidth: .infinity, alignment: .leading).inlyCard()
        InlyHintText(text: String("Footer hint"))
    }
    .preferredColorScheme(.dark)
}
#endif
