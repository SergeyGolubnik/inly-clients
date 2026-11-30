//
//  InlyCardModifier.swift
//  Inly · Кит «Sova» · Компоненты · Раскладка
//
//  Что делает: модификатор `.inlyCard()` — карточка-подложка (отступ 18, заливка белым 5.5 %, радиус 20, обводка 7 %)
//  и компактный вариант часов (отступ 8, заливка 7 %, радиус 12, без обводки).
//  Зачем: одна карточка на все экраны вместо повторов `padding + background + overlay` (раньше `gvCard`).
//  Связи: `InlyColor`, `InlySpacing`, `InlyRadius`; экраны «Разговор», «Перевод», paywall, часы; `InlyErrorCard`.
//

import SwiftUI

/// Модификатор карточки.
struct InlyCardModifier: ViewModifier {
    /// Вариант карточки.
    enum Style {
        /// Обычная карточка iPhone.
        case regular
        /// Компактная подложка часов (последние реплики).
        case compact
        /// Карточка-список: строки во всю ширину (свои поля у строк), содержимое обрезано по скруглению — кнопки свайпа
        /// доходят до краёв (список «Общения», Ф9c, владелец 15.10: «растяни рамки, используй место»).
        case list
    }

    /// Вариант карточки.
    let style: Style

    /// Отступ, заливка и обводка варианта.
    func body(content: Content) -> some View {
        switch style {
        case .regular:
            content
                .padding(InlySpacing.cardPadding)
                .background(InlyColor.surfaceCard, in: RoundedRectangle(cornerRadius: InlyRadius.card))
                .overlay(RoundedRectangle(cornerRadius: InlyRadius.card).stroke(InlyColor.surfaceCardStroke))
        case .compact:
            content
                .padding(InlySpacing.s)
                .background(InlyColor.surfaceCardCompact, in: RoundedRectangle(cornerRadius: InlyRadius.cardCompact))
        case .list:
            content
                .padding(.vertical, InlySpacing.xxs)
                .background(InlyColor.surfaceCard, in: RoundedRectangle(cornerRadius: InlyRadius.card))
                .clipShape(RoundedRectangle(cornerRadius: InlyRadius.card))
                .overlay(RoundedRectangle(cornerRadius: InlyRadius.card).stroke(InlyColor.surfaceCardStroke))
        }
    }
}

/// Подключение карточки кита к любой вью: `.inlyCard()`.
extension View {
    /// Карточка кита: `.inlyCard()` или `.inlyCard(.compact)` на часах.
    func inlyCard(_ style: InlyCardModifier.Style = .regular) -> some View {
        modifier(InlyCardModifier(style: style))
    }
}

#if DEBUG
#Preview("Карточка") {
    VStack(spacing: InlySpacing.l) {
        Text(verbatim: "Regular card").frame(maxWidth: .infinity, alignment: .leading).inlyCard()
        Text(verbatim: "Compact (watch)").inlyFont(.caption2).inlyCard(.compact)
    }
    .inlyPreviewCanvas()
}
#endif
