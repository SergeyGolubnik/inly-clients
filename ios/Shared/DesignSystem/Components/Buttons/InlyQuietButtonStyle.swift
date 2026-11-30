//
//  InlyQuietButtonStyle.swift
//  Inly · Кит «Sova» · Компоненты · Кнопки
//
//  Что делает: тихая текстовая кнопка вторичного цвета без рамки; шрифт задаёт вызывающий (`.inlyFont`).
//  Зачем: «Не сейчас», «Пропустить», «Скрыть», «Очистить», «Отключить» — одна кнопка вместо копий.
//  Связи: лист согласия, онбординг, карточки «Разговора» (фаза 4).
//

import SwiftUI

/// Стиль тихой кнопки.
struct InlyQuietButtonStyle: PrimitiveButtonStyle {
    /// Растянуть область нажатия во всю ширину (подпись по центру: «Не сейчас» в согласии).
    var fullWidth = false

    /// Кнопка без рамки с подписью цвета `.secondary`.
    func makeBody(configuration: Configuration) -> some View {
        Button(role: configuration.role, action: configuration.trigger) {
            configuration.label
        }
        #if os(watchOS)
        .buttonStyle(.plain)
        #else
        .buttonStyle(.borderless)
        #endif
        .frame(maxWidth: fullWidth ? .infinity : nil)
        .foregroundStyle(InlyColor.secondaryStyle)
    }
}

/// Доступ к тихому стилю кнопки через `.buttonStyle(.inlyQuiet)`.
extension PrimitiveButtonStyle where Self == InlyQuietButtonStyle {
    /// Тихая кнопка по содержимому.
    static var inlyQuiet: InlyQuietButtonStyle { InlyQuietButtonStyle() }

    /// Тихая кнопка; `fullWidth: true` — во всю ширину.
    static func inlyQuiet(fullWidth: Bool) -> InlyQuietButtonStyle {
        InlyQuietButtonStyle(fullWidth: fullWidth)
    }
}

#if DEBUG
#Preview("Тихая кнопка") {
    VStack(spacing: InlySpacing.l) {
        Button(String("Not now")) {}.buttonStyle(.inlyQuiet(fullWidth: true))
        HStack {
            Spacer()
            Button(String("Skip")) {}.buttonStyle(.inlyQuiet).inlyFont(.subheadline)
        }
        Button(String("Clear")) {}.buttonStyle(.inlyQuiet).inlyFont(.caption)
    }
    .inlyPreviewCanvas()
}
#endif
