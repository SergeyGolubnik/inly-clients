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
    /// «Простой режим».
    @Binding var simpleMode: Bool

    /// Выбор темы и «Простой режим».
    var body: some View {
        Section {
            InlySegmentedPicker(title: L10n.Settings.appearancePicker, selection: $appearance) { $0.title }
                .accessibilityIdentifier(AccessibilityID.appearancePicker)
            VStack(alignment: .leading, spacing: InlySpacing.xxs) {
                Toggle(L10n.Simple.mode, isOn: $simpleMode)
                    .tint(InlyColor.accent)
                    .accessibilityIdentifier(AccessibilityID.simpleMode)
                InlyHintText(text: L10n.Simple.hint)
            }
        } header: {
            Text(L10n.Settings.appearanceHeader).foregroundStyle(InlyColor.textSecondary)
        }
    }
}

#if DEBUG
#Preview("Оформление") {
    @Previewable @State var appearance = AppAppearance.system
    @Previewable @State var simple = false
    Form {
        SettingsAppearanceSection(appearance: $appearance, simpleMode: $simple)
    }
}
#endif
