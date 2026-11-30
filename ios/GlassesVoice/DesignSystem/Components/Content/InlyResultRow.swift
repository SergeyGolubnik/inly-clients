//
//  InlyResultRow.swift
//  Inly · Кит «Sova» · Содержимое
//
//  Что делает: строка результата — значок в колонке, название и пояснение слева, значение справа (цена, расстояние)
//  табличными цифрами и, если есть, кнопка-иконка (маршрут, звонок).
//  Зачем: v1.1 — карточки цен и мест на экране «Разговор»: «2,49 € · Spar», «340 м · Маршрут» (критика UX 25.09); одна
//  строка — один элемент VoiceOver, кнопка — действие доступности; без фиксированных высот (Dynamic Type до AX5).
//  Связи: ConversationResultCard, InlyIconButton, InlySize.iconColumn, InlyTextStyle.
//

import SwiftUI

/// Строка результата; все тексты уже локализованы/отформатированы вызывающим.
struct InlyResultRow: View {
    /// Значок строки (`InlySymbol.*`; nil — без значка).
    var symbol: String?
    /// Название.
    let title: String
    /// Пояснение (nil — нет).
    var detail: String?
    /// Значение справа: цена, расстояние (nil — нет).
    var value: String?
    /// Кнопка справа: значок и подпись VoiceOver (nil — нет).
    var button: (symbol: String, label: String, action: () -> Void)?
    /// Вид кнопки: главное действие строки (маршрут) — в рамке, второстепенное (ссылка) — лёгкая иконка.
    var buttonStyle: InlyIconButton.Style = .bordered

    /// Значок, тексты, значение, кнопка.
    var body: some View {
        HStack(alignment: .firstTextBaseline, spacing: InlySpacing.m) {
            if let symbol {
                Image(sova: symbol).frame(width: InlySize.iconColumn).foregroundStyle(InlyColor.accent)
            }
            VStack(alignment: .leading, spacing: InlySpacing.xxxs) {
                Text(title).inlyFont(.subheadlineEmphasized)
                if let detail {
                    Text(detail).inlyFont(.caption).foregroundStyle(InlyColor.secondaryStyle)
                }
            }
            Spacer(minLength: InlySpacing.s)
            if let value {
                Text(value).inlyFont(.headline).monospacedDigit().foregroundStyle(InlyColor.accent)
            }
            if let button {
                InlyIconButton(symbol: button.symbol, accessibilityLabel: button.label, style: buttonStyle, action: button.action)
            }
        }
        .accessibilityElement(children: .combine)
        .accessibilityActions {
            if let button { Button(button.label, action: button.action) }
        }
    }
}

#if DEBUG
#Preview("Строки результата") {
    VStack(alignment: .leading, spacing: InlySpacing.l) {
        InlyResultRow(symbol: InlySymbol.price, title: String("Tuš"), detail: String("150 ml"), value: String("3,35 €"))
        InlyResultRow(symbol: InlySymbol.places, title: String("Lekarna Center"), detail: String("Slovenska cesta 1"),
                      value: String("340 m"), button: (InlySymbol.directions, String("Route"), {}))
        InlyResultRow(title: String("Weather in Ljubljana"))
    }
    .inlyPreviewCanvas()
}
#endif
