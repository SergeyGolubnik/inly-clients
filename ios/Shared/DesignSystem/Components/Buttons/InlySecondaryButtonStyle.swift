//
//  InlySecondaryButtonStyle.swift
//  Inly · Кит «Sova» · Компоненты · Кнопки
//
//  Что делает: второстепенная кнопка — системный `.bordered`, по содержимому или во всю ширину.
//  Зачем: «Посмотреть», «Подключить», «Переподключить», «Разрешить камеру» выглядят одинаково.
//  Связи: экраны «Разговор» (карточки разговора и очков), «Перевод» (фаза 4).
//

import SwiftUI

/// Стиль второстепенной кнопки.
struct InlySecondaryButtonStyle: PrimitiveButtonStyle {
    /// Растянуть подпись во всю ширину («Посмотреть» в карточке разговора).
    var fullWidth = false

    /// Системная кнопка `.bordered`.
    func makeBody(configuration: Configuration) -> some View {
        Button(role: configuration.role, action: configuration.trigger) {
            if fullWidth {
                configuration.label.frame(maxWidth: .infinity)
            } else {
                configuration.label
            }
        }
        .buttonStyle(.bordered)
    }
}

/// Доступ к второстепенному стилю кнопки через `.buttonStyle(.inlySecondary)`.
extension PrimitiveButtonStyle where Self == InlySecondaryButtonStyle {
    /// Второстепенная кнопка по содержимому.
    static var inlySecondary: InlySecondaryButtonStyle { InlySecondaryButtonStyle() }

    /// Второстепенная кнопка; `fullWidth: true` — во всю ширину.
    static func inlySecondary(fullWidth: Bool) -> InlySecondaryButtonStyle {
        InlySecondaryButtonStyle(fullWidth: fullWidth)
    }
}

#if DEBUG
#Preview("Второстепенная кнопка") {
    VStack(spacing: InlySpacing.l) {
        Button {} label: { Label(String("Look"), sova: InlySymbol.look) }
            .buttonStyle(.inlySecondary(fullWidth: true))
        HStack(spacing: InlySpacing.m) {
            Button(String("Allow camera")) {}.buttonStyle(.inlySecondary)
            Button(String("Reconnect")) {}.buttonStyle(.inlySecondary).disabled(true)
        }
    }
    .inlyPreviewCanvas()
}
#endif
