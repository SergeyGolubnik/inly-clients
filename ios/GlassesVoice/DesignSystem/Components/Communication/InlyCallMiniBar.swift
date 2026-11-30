//
//  InlyCallMiniBar.swift
//  Inly · Кит «Sova» · Компоненты · Общение
//
//  Что делает: плашка свёрнутого звонка — полоса цвета акцента под строкой состояния на любом экране: символ трубки,
//  «Вернуться к звонку», имя и таймер; касание — вернуться к экрану звонка.
//  Зачем: план «Общение», фаза 5 (владелец 12.10, «как в WhatsApp»): переход по приложению не кладёт трубку.
//  Связи: MainTabView (слой поверх вкладок), CallViewModel (имя, фото, таймер, «развернуть»); фото собеседника вместо
//  значка трубки — план 2026-10-17-finish-2.1.
//

import SwiftUI

/// Плашка свёрнутого звонка.
struct InlyCallMiniBar: View {
    /// «Вернуться к звонку».
    let title: String
    /// Имя собеседника и таймер («Аня · 3:05»).
    let detail: String
    /// Фото собеседника вместо значка трубки; nil — значок.
    var avatar: UIImage?
    /// Касание — развернуть звонок.
    let action: () -> Void

    /// Полоса с символом, подписью и таймером.
    var body: some View {
        Button(action: action) {
            HStack(spacing: InlySpacing.s) {
                if let avatar {
                    Image(uiImage: avatar)
                        .resizable()
                        .scaledToFill()
                        .frame(width: InlySize.avatarSmall, height: InlySize.avatarSmall)
                        .clipShape(Circle())
                        .accessibilityHidden(true)
                } else {
                    Image(sova: InlySymbol.call)
                }
                Text(title)
                    .inlyFont(.bodyEmphasized)
                    .lineLimit(1)
                Spacer(minLength: InlySpacing.s)
                Text(detail)
                    .inlyFont(.caption)
                    .monospacedDigit()
                    .lineLimit(1)
            }
            .foregroundStyle(InlyColor.onAccent)
            .padding(.horizontal, InlySpacing.screenSide)
            .padding(.vertical, InlySpacing.s)
            .frame(maxWidth: .infinity, minHeight: InlySize.callMiniBar)
            .background(InlyColor.accent)
        }
        .buttonStyle(.plain)
        .accessibilityElement(children: .combine)
        .accessibilityAddTraits(.isButton)
    }
}

#if DEBUG
#Preview("Плашка звонка") {
    VStack {
        InlyCallMiniBar(title: String("Return to call"), detail: String("Anna · 3:05")) {}
        Spacer()
    }
    .inlyPreviewCanvas()
}
#endif
