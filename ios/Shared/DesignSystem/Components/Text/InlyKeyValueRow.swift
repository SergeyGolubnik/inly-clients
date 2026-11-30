//
//  InlyKeyValueRow.swift
//  Inly · Кит «Sova» · Компоненты · Текст
//
//  Что делает: строка «ключ — значение»: ключ вторичным цветом слева, значение справа (переносится вправо),
//  `.subheadline`, зазор не меньше 12 pt.
//  Зачем: строки карточек маршрута и очков (подключение, микрофон, выход, устройства).
//  Связи: «Разговор» (фаза 4).
//

import SwiftUI

/// Строка «ключ — значение»; обе строки уже готовы у вызывающего (значение — как есть, например имя устройства).
struct InlyKeyValueRow: View {
    /// Подпись слева.
    let key: String
    /// Значение справа.
    let value: String

    /// Строка с выравниванием по верху.
    var body: some View {
        HStack(alignment: .top) {
            Text(key).foregroundStyle(InlyColor.secondaryStyle)
            Spacer(minLength: InlySpacing.keyValueGap)
            Text(value).multilineTextAlignment(.trailing)
        }
        .inlyFont(.subheadline)
    }
}

#if DEBUG
#Preview("Ключ — значение") {
    VStack(spacing: InlySpacing.ml) {
        InlyKeyValueRow(key: String("Connection"), value: String("AirPods Pro"))
        InlyKeyValueRow(key: String("Microphone"), value: String("iPhone microphone"))
        InlyKeyValueRow(key: String("Output"), value: String("A very long output route name that wraps to the next line"))
    }
    .inlyCard()
    .inlyPreviewCanvas()
}
#endif
