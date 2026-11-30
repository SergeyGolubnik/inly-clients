//
//  InlyFontModifier.swift
//  Inly · Кит «Sova» · Токены
//
//  Что делает: модификатор `.inlyFont(_:)` — ставит шрифт стиля `InlyTextStyle`; крупные фиксированные кегли
//  масштабирует `@ScaledMetric(relativeTo:)` (по умолчанию тот же размер, с Dynamic Type растёт).
//  Зачем: единственный способ задать шрифт вне кита (ADR-0009).
//  Связи: `InlyTextStyle`; используют все компоненты и экраны.
//

import SwiftUI

/// Модификатор шрифта кита.
struct InlyFontModifier: ViewModifier {
    /// Стиль текста.
    let style: InlyTextStyle
    /// Кегль фиксированного стиля после Dynamic Type (для системных стилей не используется).
    @ScaledMetric private var scaledSize: CGFloat

    /// Создаёт модификатор; метрика масштабируется относительно системного стиля `style.textStyle`.
    init(style: InlyTextStyle) {
        self.style = style
        _scaledSize = ScaledMetric(wrappedValue: style.baseSize ?? 17, relativeTo: style.textStyle)
    }

    /// Применяет шрифт и трекинг стиля.
    func body(content: Content) -> some View {
        content
            .font(style.font(scaledSize: scaledSize))
            .tracking(style.tracking)
    }
}

/// Подключение типографики кита к любой вью: `.inlyFont(_:)`.
extension View {
    /// Шрифт кита: `.inlyFont(.headline)`, `.inlyFont(.heroDisplay)`.
    func inlyFont(_ style: InlyTextStyle) -> some View {
        modifier(InlyFontModifier(style: style))
    }
}
