//
//  SettingsHelpSection.swift
//  Inly · Настройки: подсказки
//
//  Что делает: раздел «Подсказки» — «Как пользоваться приложением» (онбординг) и «Оценить в App Store».
//  Зачем: владелец, 19.09 — оставить отзыв вручную можно рядом с карточкой оценки, которую StoreKit показывает после
//  удачных разговоров; инструкция открывается листом в любой момент.
//  Связи: SettingsScreen, SettingsViewModel (reviewURL, isGuidePresented), InlyFormLinkRow,
//  AccessibilityID.openGuide / rateApp.
//

import SwiftUI

/// Раздел «Подсказки».
struct SettingsHelpSection: View {
    /// Ссылка «Оценить в App Store».
    let reviewURL: URL
    /// Открыть инструкцию.
    let onOpenGuide: () -> Void

    /// Инструкция и оценка.
    var body: some View {
        Section {
            InlyFormLinkRow(L10n.Settings.helpOnboarding, symbol: InlySymbol.guide, action: onOpenGuide)
                .accessibilityIdentifier(AccessibilityID.openGuide)
            InlyFormLinkRow(L10n.Settings.helpRateApp, symbol: InlySymbol.rate, destination: reviewURL)
                .accessibilityIdentifier(AccessibilityID.rateApp)
        } header: {
            Text(L10n.Settings.helpHeader).foregroundStyle(InlyColor.textSecondary)
        }
    }
}

#if DEBUG
#Preview("Подсказки") {
    Form {
        SettingsHelpSection(reviewURL: AppLinks.writeReview, onOpenGuide: {})
    }
    .preferredColorScheme(.dark)
}
#endif
