//
//  InlyHintText.swift
//  Inly · Кит «Sova» · Компоненты · Текст
//
//  Что делает: поясняющий текст вторичного цвета — подсказка (caption) или мета-строка (caption2), слева или по центру.
//  Зачем: десятки одинаковых `Text(…).font(.caption).foregroundStyle(.secondary)` в экранах.
//  Связи: «Разговор», «Перевод», paywall (фаза 4).
//

import SwiftUI

/// Поясняющий текст; `text` уже локализован вызывающим.
struct InlyHintText: View {
    /// Вид подсказки.
    enum Kind {
        /// Подсказка: `.caption`.
        case hint
        /// Мета-строка (время, остаток сессии): `.caption2`.
        case meta
    }

    /// Текст.
    let text: String
    /// Вид (кегль).
    var kind: Kind = .hint
    /// Выравнивание строк.
    var alignment: TextAlignment = .leading

    /// Текст вторичного цвета.
    var body: some View {
        Text(text)
            .inlyFont(kind == .hint ? .caption : .caption2)
            .foregroundStyle(InlyColor.secondaryStyle)
            .multilineTextAlignment(alignment)
    }
}

#if DEBUG
#Preview("Подсказка") {
    VStack(alignment: .leading, spacing: InlySpacing.m) {
        InlyHintText(text: String("Talk hands-free: the owl listens through your headset."))
        InlyHintText(text: String("Session until 14:30"), kind: .meta)
        InlyHintText(text: String("Centred hint text for the conversation card"), alignment: .center)
    }
    .inlyPreviewCanvas()
}
#endif
