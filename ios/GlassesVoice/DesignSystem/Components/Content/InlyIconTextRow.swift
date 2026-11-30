//
//  InlyIconTextRow.swift
//  Inly · Кит «Sova» · Компоненты (iOS) · Содержимое
//
//  Что делает: пункт «SF Symbol в колонке 22 pt акцентом + текст `.callout`», выравнивание по верху.
//  Зачем: пункты листа согласия (что отправляется, сколько хранится, собеседник, аккаунт, аналитика).
//  Связи: `InlySize.iconColumn`, `InlySymbol`; согласие (фаза 4).
//

import SwiftUI

/// Пункт списка с иконкой; `text` уже локализован.
struct InlyIconTextRow: View {
    /// Имя SF Symbol (`InlySymbol.*`).
    let symbol: String
    /// Текст пункта.
    let text: String

    /// Иконка в колонке и текст.
    var body: some View {
        HStack(alignment: .top, spacing: InlySpacing.m) {
            Image(sova: symbol).frame(width: InlySize.iconColumn).foregroundStyle(InlyColor.accent)
            Text(text).inlyFont(.callout)
        }
    }
}

#if DEBUG
#Preview("Пункт с иконкой") {
    VStack(alignment: .leading, spacing: InlySpacing.xl) {
        InlyIconTextRow(symbol: InlySymbol.start, text: String("Your speech is processed by a cloud AI."))
        InlyIconTextRow(symbol: InlySymbol.retention, text: String("Nothing is stored after the session."))
        InlyIconTextRow(symbol: InlySymbol.otherPerson, text: String("Tell the other person that the call goes through the Inly server."))
    }
    .inlyPreviewCanvas()
}
#endif
