//
//  InlyBubbleLayout.swift
//  Inly · Кит / Раскладка
//
//  Что делает: столбец пузыря сообщения шириной по самому широкому элементу (текст, цитата, метка), но не шире
//  предложенного; все строки — у левого края, последняя (время и галочки) — у правого.
//  Зачем: приёмка 15.10 (владелец): «облачка по мере сообщения, но не шире чем сейчас» — `VStack` со `Spacer` в
//  нижней строке растягивал любой пузырь на всю ширину.
//  Связи: InlyMessageBubble.
//

import SwiftUI

/// Столбец пузыря: ширина по содержимому, нижняя строка справа.
struct InlyBubbleLayout: Layout {
    /// Промежуток между строками.
    var spacing: CGFloat = InlySpacing.xxs

    /// Ширина — самая широкая строка (в пределах предложенной), высота — сумма строк с промежутками.
    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) -> CGSize {
        // Размеры строк при предложенной ширине.
        let sizes = subviews.map { $0.sizeThatFits(ProposedViewSize(width: proposal.width, height: nil)) }
        let width = min(proposal.width ?? .infinity, sizes.map(\.width).max() ?? 0)
        let height = sizes.map(\.height).reduce(0, +) + spacing * CGFloat(max(0, sizes.count - 1))
        return CGSize(width: width, height: height)
    }

    /// Строки сверху вниз: последняя — к правому краю, остальные — к левому.
    func placeSubviews(in bounds: CGRect, proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) {
        // Текущая высота.
        var y = bounds.minY
        for (index, subview) in subviews.enumerated() {
            // Размер строки в ширину пузыря.
            let size = subview.sizeThatFits(ProposedViewSize(width: bounds.width, height: nil))
            let isLast = index == subviews.count - 1
            let x = isLast ? bounds.maxX - size.width : bounds.minX
            subview.place(at: CGPoint(x: x, y: y), proposal: ProposedViewSize(width: isLast ? size.width : bounds.width, height: size.height))
            y += size.height + spacing
        }
    }
}
