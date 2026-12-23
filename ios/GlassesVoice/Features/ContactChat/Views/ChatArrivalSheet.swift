//
//  ChatArrivalSheet.swift
//  Inly · Чат с контактом
//
//  Что делает: лист выбора отметки (C-0121): кому и крупные кнопки с фразами.
//  Зачем: первое касание только открывает лист — случайно отправить отметку нельзя (ADR-104).
//  Связи: ContactChatScreen, ContactChatViewModel.sendArrival, ChatLargeButton.
//

import SwiftUI

/// Лист отметки.
struct ChatArrivalSheet: View {
    /// Имя адресата.
    let name: String
    /// Фразы на языке интерфейса.
    let phrases: [String]
    /// Фраза выбрана.
    let onPick: (String) -> Void
    /// Закрыть лист.
    @Environment(\.dismiss) private var dismiss

    /// Адресат, подсказка и кнопки.
    var body: some View {
        InlySheetScaffold(title: L10n.Chat.arrivalTitle, closeTitle: L10n.Common.actionCancel, onClose: { dismiss() }) {
            Text(L10n.Chat.arrivalTo(name)).inlyFont(.screenTitle).foregroundStyle(InlyColor.textPrimary)
            Text(L10n.Chat.arrivalHint).inlyFont(.body).foregroundStyle(InlyColor.textSecondary)
            ForEach(phrases, id: \.self) { phrase in
                ChatLargeButton(title: phrase, symbol: ChatArrivalUi.symbol(ContactChatViewModel.arrivalKind(phrase)), primary: true) {
                    dismiss()
                    onPick(phrase)
                }
                .accessibilityLabel(L10n.Chat.arrivalSend(phrase))
                .accessibilityIdentifier(AccessibilityID.arrivalPhrase)
            }
        }
        .presentationDetents([.medium, .large])
    }
}

#if DEBUG
#Preview("Сообщить близким") {
    ChatArrivalSheet(name: String("Anna"), phrases: [L10n.Chat.arrivalHome, L10n.Chat.arrivalArrived]) { _ in }
}
#endif
