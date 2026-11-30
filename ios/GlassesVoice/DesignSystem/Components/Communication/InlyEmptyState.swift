//
//  InlyEmptyState.swift
//  Inly · Кит «Sova» · Компоненты · Общение
//
//  Что делает: пустое состояние экрана — знак Inly, крупный заголовок, подзаголовок и столбец действий (кнопки кита).
//  Зачем: «Ни одного пустого списка» — первая вкладка «Общение» без контактов сразу предлагает «Позвонить по ссылке»
//  и «Добавить контакт» (план §5 сценарий 1).
//  Связи: InlyMark, InlyHeroTitle-подобная типографика; CommunicationEmptyView.
//

import SwiftUI

/// Пустое состояние с действиями.
struct InlyEmptyState<Actions: View>: View {
    /// Заголовок.
    let title: String
    /// Подзаголовок; `nil` — без него.
    let subtitle: String?
    /// Кнопки действий (столбцом).
    let actions: Actions

    /// Пустое состояние; `title` и `subtitle` уже локализованы.
    init(title: String, subtitle: String? = nil, @ViewBuilder actions: () -> Actions) {
        self.title = title
        self.subtitle = subtitle
        self.actions = actions()
    }

    /// Знак Inly, тексты по центру и кнопки.
    var body: some View {
        VStack(spacing: InlySpacing.l) {
            InlyMark(size: InlySize.markIllustrationSmall)
                .accessibilityHidden(true)
            VStack(spacing: InlySpacing.s) {
                Text(title)
                    .inlyFont(.screenTitle)
                    .multilineTextAlignment(.center)
                    .accessibilityAddTraits(.isHeader)
                if let subtitle {
                    Text(subtitle)
                        .inlyFont(.callout)
                        .foregroundStyle(InlyColor.textSecondary)
                        .multilineTextAlignment(.center)
                }
            }
            VStack(spacing: InlySpacing.m) { actions }.frame(maxWidth: InlySize.controlWidth)
        }
        .frame(maxWidth: .infinity)
        .padding(.vertical, InlySpacing.xxl)
    }
}

#if DEBUG
#Preview("Пустое состояние") {
    InlyEmptyState(title: String("Your chats will appear here"), subtitle: String("Add your people with a link or QR code")) {
        Button(String("Call by link")) {}.buttonStyle(.inlyPrimary(.wide))
        Button(String("Add a contact")) {}.buttonStyle(.inlySecondary)
    }
    .inlyPreviewCanvas()
}
#endif
