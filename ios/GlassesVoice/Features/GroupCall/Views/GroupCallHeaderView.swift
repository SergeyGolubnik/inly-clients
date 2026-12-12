//
//  GroupCallHeaderView.swift
//  Inly · Групповой звонок · Подвью
//
//  Что делает: шапка экрана группового звонка — название группы и подпись «N участников» (при входе — «Подключение…»).
//  Зачем: кто и сколько — первое, что нужно знать в звонке с группой (ADR-078 п.8); подписи только через L10n, а
//  значения считает модель (GroupCallViewModel).
//  Связи: GroupCallViewModel (`title`, `subtitle`), GroupCallScreen.
//

import SwiftUI

/// Шапка группового звонка.
struct GroupCallHeaderView: View {
    /// Название группы.
    let title: String
    /// «Подключение…» или «N участников».
    let subtitle: String

    /// Название и подпись по центру.
    var body: some View {
        VStack(spacing: InlySpacing.xs) {
            Text(title)
                .inlyFont(.screenTitle)
                .foregroundStyle(InlyColor.textPrimary)
                .lineLimit(1)
                .multilineTextAlignment(.center)
                .accessibilityAddTraits(.isHeader)
            Text(subtitle)
                .inlyFont(.callout)
                .foregroundStyle(InlyColor.textSecondary)
                .lineLimit(1)
        }
        .frame(maxWidth: .infinity)
    }
}

#if DEBUG
#Preview("Групповой звонок: шапка") {
    GroupCallHeaderView(title: String("Семья"), subtitle: String("3 участника"))
        .inlyPreviewCanvas()
        .preferredColorScheme(.dark)
}
#endif
