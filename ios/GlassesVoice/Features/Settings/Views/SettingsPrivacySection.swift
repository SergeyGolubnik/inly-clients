//
//  SettingsPrivacySection.swift
//  Inly · Настройки: конфиденциальность
//
//  Что делает: раздел «Конфиденциальность» — ссылка на политику; в DEBUG семь касаний заголовка открывают разделы
//  разработчика.
//  Зачем: ADR-026 — в приложении нет сторонней аналитики и сторонних отчётов о падениях (падения — в App Store
//  Connect), поэтому пользователю нечего выключать: в разделе остаётся только политика.
//  Связи: SettingsScreen, SettingsViewModel (privacyURL, unlockDeveloper), InlyFormLinkRow.
//

import SwiftUI

/// Раздел «Конфиденциальность».
struct SettingsPrivacySection: View {
    /// Ссылка на политику конфиденциальности.
    let policyURL: URL
    /// Семь касаний заголовка (только DEBUG): открыть разделы разработчика.
    let onUnlockDeveloper: () -> Void

    /// Ссылка на политику.
    var body: some View {
        Section {
            InlyFormLinkRow(L10n.Settings.privacyPolicyLink, symbol: InlySymbol.privacy, destination: policyURL)
        } header: {
            Text(L10n.Common.linkPrivacy).foregroundStyle(InlyColor.textSecondary)
                #if DEBUG
                .onTapGesture(count: SettingsViewModel.developerUnlockTapCount, perform: onUnlockDeveloper)
                #endif
        }
    }
}

#if DEBUG
#Preview("Конфиденциальность") {
    Form {
        SettingsPrivacySection(policyURL: AppLinks.privacy, onUnlockDeveloper: {})
    }
    .preferredColorScheme(.dark)
}
#endif
