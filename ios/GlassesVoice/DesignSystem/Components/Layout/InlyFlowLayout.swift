//
//  InlyFlowLayout.swift
//  Inly · Дизайн-система · Раскладка
//
//  Что делает: ставит элементы в ряд по центру и переносит не поместившиеся на следующий.
//  Зачем: кнопки простого режима не занимают треть экрана столбцом, а на крупном шрифте не рвут слова.
//  Связи: ContactChatScreen (`simpleActions`), C-0116.
//

import SwiftUI

/// Ряды с переносом.
struct InlyFlowLayout: Layout {
    /// Промежуток между элементами и рядами.
    let spacing: CGFloat

    /// Один ряд: номера элементов и его размер.
    private struct Row {
        /// Номера элементов.
        var items: [Int] = []
        /// Размер ряда.
        var size = CGSize.zero
    }

    /// Высота всех рядов.
    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) -> CGSize {
        let rows = rows(width: proposal.width ?? .infinity, sizes: sizes(proposal.width, subviews))
        return CGSize(width: rows.map(\.size.width).max() ?? 0,
                      height: rows.map(\.size.height).reduce(0, +) + spacing * CGFloat(max(0, rows.count - 1)))
    }

    /// Каждый ряд по центру.
    func placeSubviews(in bounds: CGRect, proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) {
        let sizes = sizes(bounds.width, subviews)
        var top = bounds.minY
        for row in rows(width: bounds.width, sizes: sizes) {
            var left = bounds.midX - row.size.width / 2
            for index in row.items {
                subviews[index].place(at: CGPoint(x: left, y: top + (row.size.height - sizes[index].height) / 2),
                                      proposal: ProposedViewSize(sizes[index]))
                left += sizes[index].width + spacing
            }
            top += row.size.height + spacing
        }
    }

    /// Размеры элементов: не шире всего ряда.
    private func sizes(_ width: CGFloat?, _ subviews: Subviews) -> [CGSize] {
        subviews.map { $0.sizeThatFits(ProposedViewSize(width: width, height: nil)) }
    }

    /// Распределить элементы по рядам.
    private func rows(width: CGFloat, sizes: [CGSize]) -> [Row] {
        var rows: [Row] = []
        for (index, size) in sizes.enumerated() {
            // Полпункта — на округление ширины между измерением и расстановкой.
            if let last = rows.last, last.size.width + spacing + size.width <= width + 0.5 {
                rows[rows.count - 1].items.append(index)
                rows[rows.count - 1].size = CGSize(width: last.size.width + spacing + size.width,
                                                   height: max(last.size.height, size.height))
            } else {
                rows.append(Row(items: [index], size: size))
            }
        }
        return rows
    }
}

#if DEBUG
#Preview("Ряды с переносом") {
    InlyFlowLayout(spacing: InlySpacing.s) {
        ForEach(["Shopping", "Calendar", "Albums"], id: \.self) { title in
            Button(title) {}.buttonStyle(.inlySecondary)
        }
    }
    .inlyPreviewCanvas()
}
#endif
