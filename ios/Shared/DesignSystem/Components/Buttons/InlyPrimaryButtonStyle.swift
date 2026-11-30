//
//  InlyPrimaryButtonStyle.swift
//  Inly · Кит «Sova» · Компоненты · Кнопки
//
//  Что делает: главная кнопка — `.borderedProminent`, заливка цветом тона, тёмная подпись; размеры `InlyButtonSize`.
//  `.inlyDestructive` — та же кнопка тоном языка пользователя (коралл: «Стоп» на часах).
//  Зачем: одна главная кнопка вместо шести копий (инвентарь UI); роль, `disabled`, идентификатор и подпись
//  доступности задаёт вызывающий снаружи — они доходят до системной кнопки.
//  Связи: `InlyButtonSize`, `InlyTone`, `InlySpacing`, `InlySize`; экраны «Разговор», «Перевод», согласие, онбординг,
//  paywall, часы (фаза 4).
//

import SwiftUI

/// Стиль главной кнопки. `PrimitiveButtonStyle`, потому что внутри — системный `.borderedProminent`.
struct InlyPrimaryButtonStyle: PrimitiveButtonStyle {
    /// Размер (шрифт, ширина, отступ, цвет подписи).
    var size: InlyButtonSize = .standard
    /// Тон заливки.
    var tone: InlyTone = .accent

    /// Системная кнопка с подписью по размеру.
    func makeBody(configuration: Configuration) -> some View {
        Button(role: configuration.role, action: configuration.trigger) {
            styledLabel(configuration.label)
        }
        .buttonStyle(.borderedProminent)
        .tint(tone.color)
        .foregroundStyle(size.ink)
    }

    /// Подпись: шрифт, ширина и вертикальный отступ размера — в том же порядке модификаторов, что в экранах.
    @ViewBuilder
    private func styledLabel(_ label: Configuration.Label) -> some View {
        switch size {
        case .hero:
            label.inlyFont(.headline).frame(maxWidth: .infinity).padding(.vertical, InlySpacing.buttonHeroVertical)
        case .wide:
            label.fontWeight(.semibold).frame(maxWidth: .infinity)
        case .tall:
            label.fontWeight(.semibold).frame(maxWidth: .infinity).padding(.vertical, InlySpacing.buttonTallVertical)
        case .compact:
            label.fontWeight(.semibold).frame(minWidth: InlySize.compactButtonMinWidth)
        case .watch:
            label.inlyFont(.headline).frame(maxWidth: .infinity)
        }
    }
}

/// Доступ к главному стилю кнопки через `.buttonStyle(.inlyPrimary)`.
extension PrimitiveButtonStyle where Self == InlyPrimaryButtonStyle {
    /// Главная кнопка платформенного размера (`.hero` на iPhone, `.watch` на часах).
    static var inlyPrimary: InlyPrimaryButtonStyle { InlyPrimaryButtonStyle() }

    /// Главная кнопка заданного размера: `.buttonStyle(.inlyPrimary(.compact))`.
    static func inlyPrimary(_ size: InlyButtonSize) -> InlyPrimaryButtonStyle {
        InlyPrimaryButtonStyle(size: size)
    }

    /// Главная кнопка остановки/опасного действия (коралл) платформенного размера.
    static var inlyDestructive: InlyPrimaryButtonStyle { InlyPrimaryButtonStyle(tone: .user) }

    /// Главная кнопка остановки/опасного действия заданного размера.
    static func inlyDestructive(_ size: InlyButtonSize) -> InlyPrimaryButtonStyle {
        InlyPrimaryButtonStyle(size: size, tone: .user)
    }
}

#if DEBUG
#Preview("Главная кнопка") {
    VStack(spacing: InlySpacing.l) {
        Button {} label: { Label(String("Start conversation"), sova: InlySymbol.start) }
            .buttonStyle(.inlyPrimary)
        Button {} label: { Label(String("End conversation"), sova: InlySymbol.stop) }
            .buttonStyle(.inlyPrimary)
            .disabled(true)
        Button {} label: { Text(verbatim: "I agree") }
            .buttonStyle(.inlyPrimary(.wide))
        Button {} label: { Text(verbatim: "Next") }
            .buttonStyle(.inlyPrimary(.tall))
        HStack {
            Button {} label: { Text(verbatim: "$4.99") }
                .buttonStyle(.inlyPrimary(.compact))
            Button {} label: { ProgressView() }
                .buttonStyle(.inlyPrimary(.compact))
        }
        Button {} label: { Label(String("Stop"), sova: InlySymbol.stop) }
            .buttonStyle(.inlyDestructive(.watch))
    }
    .inlyPreviewCanvas()
}
#endif
