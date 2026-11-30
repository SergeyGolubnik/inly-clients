//
//  InlyReadableWidthModifier.swift
//  Inly · Кит «Sova» · Компоненты · Раскладка
//
//  Что делает: модификатор `.inlyReadableWidth()` — колонка шириной до 720 pt по центру.
//  Зачем: на iPad карточки не растягиваются на весь экран (владелец, 18.09; раньше `gvReadableWidth`).
//  Связи: `InlySize.readableWidth`; `InlyScreenScaffold`, `InlySheetScaffold`, онбординг.
//

import SwiftUI

/// Модификатор читаемой ширины.
struct InlyReadableWidthModifier: ViewModifier {
    /// Ограничивает ширину и центрирует колонку.
    func body(content: Content) -> some View {
        content
            .frame(maxWidth: InlySize.readableWidth)
            .frame(maxWidth: .infinity)
    }
}

/// Подключение читаемой ширины к любой вью: `.inlyReadableWidth()`.
extension View {
    /// Колонка шириной с телефон по центру широкого экрана.
    func inlyReadableWidth() -> some View {
        modifier(InlyReadableWidthModifier())
    }
}

#if DEBUG
#Preview("Читаемая ширина") {
    Text(verbatim: "Column up to 720 pt, centred on iPad")
        .frame(maxWidth: .infinity, alignment: .leading)
        .inlyCard()
        .inlyReadableWidth()
        .inlyPreviewCanvas()
}
#endif
