//
//  InlyActionRow.swift
//  Inly · Кит «Sova» · Компоненты (iOS) · Управление
//
//  Что делает: строка-действие «иконка + подпись» на всю ширину карточки, высотой не меньше 44 pt; разрушительная — красная.
//  Зачем: InlyFormLinkRow рассчитана на Form — в карточке вне Form строки сжимались до 20 pt по центру (приёмка TF-3, 13.10:
//  лист «Что случилось?» и действия карточки контакта); касание ≥ 44 pt — правило плана «Общение» §5 «Доступность».
//  Связи: InlySymbol, InlySize.minTapHeight; ContactDetailSheet. Идентификатор доступности — снаружи.
//

import SwiftUI

/// Строка-действие для карточки (`inlyCard`) вне `Form`; `title` уже локализован.
struct InlyActionRow: View {
    /// Подпись строки.
    let title: String
    /// Имя SF Symbol (`InlySymbol.*`).
    let symbol: String
    /// Разрушительное действие (удалить) — системный красный.
    let isDestructive: Bool
    /// Действие по касанию.
    let action: () -> Void

    /// Строка с подписью, иконкой и действием; `isDestructive` — красная.
    init(_ title: String, symbol: String, isDestructive: Bool = false, action: @escaping () -> Void) {
        self.title = title
        self.symbol = symbol
        self.isDestructive = isDestructive
        self.action = action
    }

    /// Кнопка на всю ширину: метка слева, касание — по всей строке.
    var body: some View {
        Button(role: isDestructive ? .destructive : nil, action: action) {
            Label(title, sova: symbol)
                .frame(maxWidth: .infinity, minHeight: InlySize.minTapHeight, alignment: .leading)
                .contentShape(Rectangle())
        }
    }
}

#if DEBUG
#Preview("Строки-действия") {
    VStack(spacing: InlySpacing.xxs) {
        InlyActionRow(String("Rename"), symbol: InlySymbol.edit) {}
        InlyActionRow(String("Delete contact"), symbol: InlySymbol.delete, isDestructive: true) {}
    }
    .inlyCard()
    .padding()
    .preferredColorScheme(.dark)
}
#endif
