//
//  InlySoftTopEdgeModifier.swift
//  Inly · Кит «Sova» · Компоненты (iOS) · Раскладка
//
//  Что делает: модификатор `.inlySoftTopEdge()` — мягкий край прокрутки сверху (`scrollEdgeEffectStyle`, iOS 26);
//  на iOS 18–25 ничего не меняет (там край прокрутки обычный).
//  Зачем: минимальная iOS 18 (ADR-0026, владелец 11.10) — API iOS 26 только под `#available`, экраны об этом не знают.
//  Связи: InlyScreenScaffold (аудит 19.09: строка состояния не ложится прямо на прокрученный текст).
//

import SwiftUI

/// Мягкий край прокрутки сверху там, где он есть.
struct InlySoftTopEdgeModifier: ViewModifier {
    /// iOS 26+: мягкий край; ниже — содержимое как есть.
    func body(content: Content) -> some View {
        if #available(iOS 26, *) {
            content.scrollEdgeEffectStyle(.soft, for: .top)
        } else {
            content
        }
    }
}

/// Подключение мягкого края к прокрутке: `.inlySoftTopEdge()`.
extension View {
    /// Мягкий край прокрутки сверху (iOS 26+).
    func inlySoftTopEdge() -> some View {
        modifier(InlySoftTopEdgeModifier())
    }
}

#if DEBUG
#Preview("Мягкий край сверху") {
    ScrollView {
        ForEach(0..<30, id: \.self) { index in
            Text(verbatim: "Row \(index)").frame(maxWidth: .infinity, alignment: .leading).inlyCard()
        }
    }
    .inlySoftTopEdge()
    .inlyPreviewCanvas()
}
#endif
