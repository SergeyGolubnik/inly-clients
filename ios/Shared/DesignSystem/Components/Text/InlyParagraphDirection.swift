//
//  InlyParagraphDirection.swift
//  Inly · Кит «Sova» · Компоненты · Текст
//
//  Что делает: модификатор `.inlyParagraphDirection(rightToLeft:)` — абзац на всю ширину строки по своему письму:
//  край выравнивания и место знаков препинания — как у текста, а не как у языка интерфейса.
//  Зачем: интерфейс с арабским и ивритом (07.10): реплика на другом письме иначе прижималась
//  бы к чужому краю, а точка или вопросительный знак уезжали в начало строки.
//  Связи: ScriptDirection (решает направление), пузырь сообщения и цитата.
//

import SwiftUI

/// Абзац с собственным направлением письма.
extension View {
    /// Абзац по своему письму: справа налево (`rightToLeft`) или слева направо, на всю ширину строки.
    func inlyParagraphDirection(rightToLeft: Bool) -> some View {
        frame(maxWidth: .infinity, alignment: .leading)
            .environment(\.layoutDirection, rightToLeft ? .rightToLeft : .leftToRight)
    }
}

#if DEBUG
#Preview("Абзацы на разном письме") {
    VStack(alignment: .leading, spacing: InlySpacing.m) {
        InlyHintText(text: String("Where is the station?")).inlyParagraphDirection(rightToLeft: false)
        InlyHintText(text: String("أين المحطة؟")).inlyParagraphDirection(rightToLeft: true)
        InlyHintText(text: String("איפה התחנה?")).inlyParagraphDirection(rightToLeft: true)
    }
    .inlyPreviewCanvas()
}
#endif
