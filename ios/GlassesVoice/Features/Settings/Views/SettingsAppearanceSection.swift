//
//  SettingsAppearanceSection.swift
//  Inly · Настройки: тема
//
//  Что делает: раздел «Оформление» — выбор темы: как в системе, светлая или тёмная.
//  Зачем: владелец 16.10 — приложение по теме телефона и с выбором в настройках (как сайт — по теме браузера).
//  Связи: SettingsScreen, SettingsViewModel (appearance), InlySegmentedPicker, AppAppearance+Display,
//  AccessibilityID.appearancePicker (UI-тесты).
//

import SwiftUI

/// Раздел «Оформление».
struct SettingsAppearanceSection: View {
    /// Выбранная тема.
    @Binding var appearance: AppAppearance

    /// Сегментированный выбор темы.
    var body: some View {
        Section {
            InlySegmentedPicker(title: L10n.Settings.appearancePicker, selection: $appearance) { $0.title }
                .accessibilityIdentifier(AccessibilityID.appearancePicker)
        } header: {
            Text(L10n.Settings.appearanceHeader)
        }
    }
}

#if DEBUG
#Preview("Оформление") {
    @Previewable @State var appearance = AppAppearance.system
    Form {
        SettingsAppearanceSection(appearance: $appearance)
    }
}
#endif
