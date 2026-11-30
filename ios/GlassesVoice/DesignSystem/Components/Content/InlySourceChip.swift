//
//  InlySourceChip.swift
//  Inly · Кит «Sova» · Содержимое
//
//  Что делает: чип-источник — капсула со значком ссылки и именем сайта; касание открывает источник.
//  Зачем: v1.1 (ADR-0012): OpenAI требует показывать источники поиска заметно и кликабельно; в карточке результата
//  источники — домены-чипы, а не длинные ссылки (критика UX 25.09). Один элемент VoiceOver с подсказкой.
//  Связи: ConversationResultCard, InlyChip (тот же вид капсулы), InlySymbol.link, InlyOpacity.chipFill.
//

import SwiftUI

/// Чип-источник: `title` уже локализован или это имя сайта.
struct InlySourceChip: View {
    /// Имя сайта.
    let title: String
    /// Подсказка VoiceOver («Открыть источник»).
    let accessibilityHint: String
    /// Касание.
    let action: () -> Void

    /// Капсула со значком ссылки.
    var body: some View {
        Button(action: action) {
            Label(title, sova: InlySymbol.link)
                .labelStyle(.titleAndIcon)
                .inlyFont(.caption2Semibold)
                .lineLimit(1)
                .padding(.horizontal, InlySpacing.s)
                .padding(.vertical, InlySpacing.xxs)
                .background(InlyColor.accent.opacity(InlyOpacity.chipFill), in: Capsule())
                .foregroundStyle(InlyColor.accent)
        }
        .buttonStyle(.plain)
        .accessibilityHint(accessibilityHint)
    }
}

#if DEBUG
#Preview("Источники") {
    HStack(spacing: InlySpacing.s) {
        InlySourceChip(title: String("arso.gov.si"), accessibilityHint: String("Open"), action: {})
        InlySourceChip(title: String("tus.si"), accessibilityHint: String("Open"), action: {})
    }
    .inlyPreviewCanvas()
}
#endif
