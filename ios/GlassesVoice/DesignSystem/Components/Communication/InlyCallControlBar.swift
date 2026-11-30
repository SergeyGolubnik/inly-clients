//
//  InlyCallControlBar.swift
//  Inly · Кит «Sova» · Компоненты · Общение
//
//  Что делает: панель кнопок звонка — ряд кругов с промежутком `InlySpacing.screen`, а если он не влезает (5 кнопок:
//  видео и чат гостя, 416 pt > 375–402 pt) — равные колонки по ширине экрана; в ar/he зеркалится системой.
//  Зачем: один вид панели у исходящего, входящего по ссылке и активного звонка (план §5 сценарий 5).
//  Связи: InlyCallControlButton, CallActiveView.
//

import SwiftUI

/// Панель кнопок звонка.
struct InlyCallControlBar<Content: View>: View {
    /// Кнопки панели.
    let content: Content

    /// Панель с кнопками `content`.
    init(@ViewBuilder content: () -> Content) {
        self.content = content()
    }

    /// Кнопки в ряд с равными промежутками; не влезают — равные колонки на всю ширину (решение 17.10, Ф3).
    var body: some View {
        ViewThatFits(in: .horizontal) {
            HStack(alignment: .top, spacing: InlySpacing.screen) {
                content
            }
            HStack(alignment: .top, spacing: 0) {
                ForEach(subviews: content) { button in
                    button.frame(maxWidth: .infinity)
                }
            }
        }
        .frame(maxWidth: .infinity)
        .padding(.vertical, InlySpacing.l)
    }
}

#if DEBUG
#Preview("Панель звонка") {
    InlyCallControlBar {
        InlyCallControlButton(symbol: InlySymbol.micSlash, title: String("Mute")) {}
        InlyCallControlButton(symbol: InlySymbol.speaker, title: String("Speaker")) {}
        InlyCallControlButton(symbol: InlySymbol.phoneDown, title: String("End"), style: .end) {}
    }
    .inlyPreviewCanvas()
}

#Preview("Панель звонка: 5 кнопок, 375 pt") {
    InlyCallControlBar {
        InlyCallControlButton(symbol: InlySymbol.micSlash, title: String("Mute")) {}
        InlyCallControlButton(symbol: InlySymbol.message, title: String("Chat")) {}
        InlyCallControlButton(symbol: InlySymbol.speaker, title: String("Speaker")) {}
        InlyCallControlButton(symbol: InlySymbol.video, title: String("Video")) {}
        InlyCallControlButton(symbol: InlySymbol.phoneDown, title: String("End"), style: .end) {}
    }
    .frame(width: 375)
    .inlyPreviewCanvas()
}
#endif
