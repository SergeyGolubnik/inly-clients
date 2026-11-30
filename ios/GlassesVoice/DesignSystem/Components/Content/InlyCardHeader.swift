//
//  InlyCardHeader.swift
//  Inly · Кит «Sova» · Компоненты (iOS) · Содержимое
//
//  Что делает: заголовок карточки — метка «иконка + текст» `.headline`, распорка и дополнение справа
//  (кнопка обновления, индикатор загрузки).
//  Зачем: одинаковые шапки карточек «Гарнитура» и «Очки».
//  Связи: `InlySymbol`, `InlyIconButton`; «Разговор» (фаза 4).
//

import SwiftUI

/// Заголовок карточки; `title` уже локализован.
struct InlyCardHeader<Trailing: View>: View {
    /// Текст заголовка.
    let title: String
    /// Имя SF Symbol (`InlySymbol.*`).
    let symbol: String
    /// Дополнение справа.
    let trailing: Trailing

    /// Заголовок с дополнением справа.
    init(_ title: String, symbol: String, @ViewBuilder trailing: () -> Trailing) {
        self.title = title
        self.symbol = symbol
        self.trailing = trailing()
    }

    /// Метка, распорка, дополнение.
    var body: some View {
        HStack {
            Label(title, sova: symbol)
                .inlyFont(.headline)
            Spacer()
            trailing
        }
    }
}

/// Удобные варианты заголовка карточки.
extension InlyCardHeader where Trailing == EmptyView {
    /// Заголовок без дополнения.
    init(_ title: String, symbol: String) {
        self.init(title, symbol: symbol) { EmptyView() }
    }
}

#if DEBUG
#Preview("Заголовок карточки") {
    VStack(alignment: .leading, spacing: InlySpacing.l) {
        InlyCardHeader(String("Headset"), symbol: InlySymbol.headset) {
            InlyIconButton(symbol: InlySymbol.refresh, accessibilityLabel: String("Refresh")) {}
        }
        InlyCardHeader(String("Ray-Ban Meta"), symbol: InlySymbol.glasses) {
            ProgressView().controlSize(.small)
        }
        InlyCardHeader(String("Plain header"), symbol: InlySymbol.start)
    }
    .inlyCard()
    .inlyPreviewCanvas()
}
#endif
