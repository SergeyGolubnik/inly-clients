//
//  CommunicationContactsSection.swift
//  Inly · Общение · Подвью
//
//  Что делает: карточка «Контакты» — контакты пользователя; касание открывает чат; строки — со свайпом и меню (Ф9c).
//  Встроенной «Совы (проверка связи)» здесь больше нет — проверка в Настройках (владелец 19.10).
//  Зачем: список «как в WhatsApp» — только люди, без служебных строк.
//  Связи: InlyContactRow, ContactRowModel, CommunicationScreen.
//

import SwiftUI

/// Список контактов.
struct CommunicationContactsSection: View {
    /// Строки контактов.
    let rows: [ContactRowModel]
    /// Касание контакта.
    let onSelect: (String) -> Void
    /// Какая строка открыта свайпом (Ф9c).
    var openSwipeID: Binding<String?> = .constant(nil)
    /// Действия чата (закрепить, без звука, архив, удалить; Ф9c).
    var actions = CommunicationChatActions(pin: { _ in }, mute: { _ in }, archive: { _ in }, delete: { _ in })

    /// Заголовок и строки в карточке.
    var body: some View {
        VStack(alignment: .leading, spacing: InlySpacing.s) {
            InlyOverlineHeader(L10n.Communication.sectionContacts)
            VStack(spacing: 0) {
                ForEach(rows) { row in
                    if row.id != rows.first?.id { Divider().padding(.leading, InlySpacing.listDividerInset) }
                    CommunicationChatRow(row: row, openSwipeID: openSwipeID, actions: actions, onSelect: onSelect)
                }
            }
            .inlyCard(.list)
        }
    }
}

#if DEBUG
#Preview("Общение: контакты") {
    CommunicationContactsSection(rows: CommunicationPreviewData.contactRows, onSelect: { _ in })
        .inlyPreviewCanvas()
}
#endif
