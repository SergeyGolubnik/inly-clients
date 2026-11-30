//
//  InlyLegalLinks.swift
//  Inly · Кит «Sova» · Компоненты (iOS) · Содержимое
//
//  Что делает: ряд юридических ссылок (`.caption`, промежуток 18) и необязательное дополнение справа
//  (кнопка «Обновить» в paywall).
//  Зачем: «Конфиденциальность» и «Условия» в согласии и paywall сейчас сделаны по-разному и в разном порядке;
//  кит даёт один ряд, порядок задаёт вызывающий.
//  Связи: `InlyLegalLink`; согласие, paywall (фаза 4).
//

import SwiftUI

/// Ряд юридических ссылок.
struct InlyLegalLinks<Trailing: View>: View {
    /// Ссылки в порядке показа.
    let links: [InlyLegalLink]
    /// Дополнение справа (за распоркой).
    let trailing: Trailing
    /// Есть ли дополнение (без него распорка не нужна).
    private let hasTrailing: Bool

    /// Ряд ссылок с дополнением справа.
    init(links: [InlyLegalLink], @ViewBuilder trailing: () -> Trailing) {
        self.links = links
        self.trailing = trailing()
        self.hasTrailing = true
    }

    /// Ссылки, распорка (если есть дополнение) и дополнение.
    var body: some View {
        HStack(spacing: InlySpacing.xl) {
            ForEach(links) { item in
                Link(item.title, destination: item.url)
            }
            if hasTrailing {
                Spacer()
                trailing
            }
        }
        .inlyFont(.caption)
    }
}

/// Удобные варианты ряда юридических ссылок.
extension InlyLegalLinks where Trailing == EmptyView {
    /// Ряд ссылок без дополнения.
    init(links: [InlyLegalLink]) {
        self.links = links
        self.trailing = EmptyView()
        self.hasTrailing = false
    }
}

#if DEBUG
#Preview("Юридические ссылки") {
    VStack(alignment: .leading, spacing: InlySpacing.xl) {
        InlyLegalLinks(links: InlyLegalLink.previewLinks)
        InlyLegalLinks(links: InlyLegalLink.previewLinks) {
            Button {} label: { Label(String("Refresh"), sova: InlySymbol.refresh) }
        }
    }
    .inlyPreviewCanvas()
}
#endif
