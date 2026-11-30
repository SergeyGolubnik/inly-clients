//
//  CommunicationEmptyView.swift
//  Inly · Общение · Подвью
//
//  Что делает: пустая вкладка «Чаты» — «Здесь появятся ваши чаты», две кнопки («Позвонить по ссылке» — главная,
//  «Добавить контакт»).
//  Зачем: «Ни одного пустого списка» (план §5 сценарий 1): первое касание сразу ведёт к звонку.
//  Связи: InlyEmptyState, InlyHintText, CommunicationScreen, AccessibilityID.
//

import SwiftUI

/// Пустое состояние вкладки «Общение».
struct CommunicationEmptyView: View {
    /// «Позвонить по ссылке».
    let onCallByLink: () -> Void
    /// «Добавить контакт».
    let onAddContact: () -> Void

    /// Знак Inly, тексты и две кнопки.
    var body: some View {
        InlyEmptyState(title: L10n.Communication.emptyTitle, subtitle: L10n.Communication.emptySubtitle) {
            Button(L10n.Communication.actionCallByLink, action: onCallByLink)
                .buttonStyle(.inlyPrimary(.wide))
                .accessibilityIdentifier(AccessibilityID.communicationCallByLink)
            Button(L10n.Communication.actionAddContact, action: onAddContact)
                .buttonStyle(.inlySecondary(fullWidth: true))
                .accessibilityIdentifier(AccessibilityID.communicationAddContact)

        }
    }
}

#if DEBUG
#Preview("Общение: пусто") {
    CommunicationEmptyView(onCallByLink: {}, onAddContact: {})
        .inlyPreviewCanvas()
}
#endif
