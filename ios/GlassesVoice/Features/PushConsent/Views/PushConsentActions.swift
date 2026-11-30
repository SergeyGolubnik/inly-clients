//
//  PushConsentActions.swift
//  Inly · Уведомления: лист согласия · Подвью
//
//  Что делает: текст согласия и кнопки «Разрешить» / «Не сейчас» листа уведомлений.
//  Зачем: пуш-уведомления (владелец 26.09, ADR-0018): текст согласия на советы и новости стоит прямо над кнопкой —
//  явное согласие в интерфейсе приложения (Guideline 4.5.4).
//  Связи: PushConsentScreen, кит Sova* (кнопки), AccessibilityID.
//

import SwiftUI

/// Текст согласия и кнопки листа уведомлений.
struct PushConsentActions: View {
    /// Текст согласия.
    let footer: String
    /// Подпись «Разрешить».
    let allowTitle: String
    /// Подпись «Не сейчас».
    let laterTitle: String
    /// Действие «Разрешить».
    let onAllow: () -> Void
    /// Действие «Не сейчас».
    let onLater: () -> Void

    /// Текст и две кнопки столбцом.
    var body: some View {
        VStack(alignment: .leading, spacing: InlySpacing.xl) {
            Text(footer)
                .inlyFont(.footnote)
                .foregroundStyle(InlyColor.secondaryStyle)
            Button(action: onAllow) { Text(allowTitle) }
                .buttonStyle(.inlyPrimary(.wide))
                .accessibilityIdentifier(AccessibilityID.pushConsentAllow)
            Button(laterTitle, action: onLater)
                .buttonStyle(.inlyQuiet(fullWidth: true))
                .accessibilityIdentifier(AccessibilityID.pushConsentLater)
        }
    }
}

#if DEBUG
#Preview("Кнопки листа уведомлений") {
    PushConsentActions(footer: L10n.Push.consentFooter, allowTitle: L10n.Push.consentActionAllow,
                       laterTitle: L10n.Push.consentActionLater, onAllow: {}, onLater: {})
        .inlyPreviewCanvas()
}
#endif
