//
//  SettingsNotificationsSection.swift
//  Inly · Настройки · Подвью
//
//  Что делает: раздел «Уведомления» — выключатель «Советы и новости», пояснение; iOS запретила уведомления — строка
//  «Открыть настройки iPhone», iOS ещё не спрашивала — «Включить уведомления».
//  Зачем: пуш-уведомления (владелец 26.09, ADR-0018): Guideline 4.5.4 требует способ отказаться от маркетинговых
//  пушей в самом приложении; уведомления о звонках и сообщениях ассистента от выключателя не зависят.
//  Связи: SettingsScreen, SettingsViewModel (+Notifications), кит Sova* (InlyFormLinkRow), AccessibilityID.
//

import SwiftUI

/// Раздел «Уведомления».
struct SettingsNotificationsSection: View {
    /// «Советы и новости» включены.
    @Binding var isTipsEnabled: Bool
    /// Пояснение под разделом.
    let footer: String
    /// Ссылка на настройки уведомлений Inly в iOS (nil — строки нет).
    let systemSettingsURL: URL?
    /// Показать «Включить уведомления» (iOS ещё не спрашивала).
    let showsEnable: Bool
    /// «Включить уведомления».
    let onEnable: () -> Void

    /// Выключатель, строки действий и пояснение.
    var body: some View {
        Section {
            Toggle(L10n.Settings.notificationsTips, isOn: $isTipsEnabled)
                .accessibilityIdentifier(AccessibilityID.settingsPushTips)
            if showsEnable {
                InlyFormLinkRow(L10n.Settings.notificationsEnable, symbol: InlySymbol.notifications, action: onEnable)
            }
            if let systemSettingsURL {
                InlyFormLinkRow(L10n.Settings.notificationsOpenSystemSettings, symbol: InlySymbol.settings, destination: systemSettingsURL)
            }
        } header: {
            Text(L10n.Settings.notificationsHeader).foregroundStyle(InlyColor.textSecondary)
        } footer: {
            Text(footer).foregroundStyle(InlyColor.textSecondary)
        }
    }
}

#if DEBUG
#Preview("Уведомления: разрешены") {
    @Previewable @State var tips = true
    Form {
        SettingsNotificationsSection(isTipsEnabled: $tips, footer: L10n.Settings.notificationsFooter, systemSettingsURL: nil,
                                     showsEnable: false, onEnable: {})
    }
    .preferredColorScheme(.dark)
}

#Preview("Уведомления: запрещены в iOS") {
    @Previewable @State var tips = false
    Form {
        SettingsNotificationsSection(isTipsEnabled: $tips, footer: L10n.Settings.notificationsFooterDenied,
                                     systemSettingsURL: AppLinks.privacy, showsEnable: false, onEnable: {})
    }
    .preferredColorScheme(.dark)
}
#endif
