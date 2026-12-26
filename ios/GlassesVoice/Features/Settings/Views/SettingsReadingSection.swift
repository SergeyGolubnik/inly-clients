//
//  SettingsReadingSection.swift
//  Inly · Настройки: режим чтения
//
//  Что делает: размер текста, «Высокий контраст» и «Жирный текст» (C-0126, ADR-116) с образцом сообщения.
//  Зачем: для слабого зрения всё в одном месте и сразу видно; действует поверх настроек телефона.
//  Связи: SettingsScreen, SettingsViewModel, AppearanceApplier (ставит окнам); Android — SettingsAppearanceSection.kt.
//

import SwiftUI

/// Раздел «Размер текста».
struct SettingsReadingSection: View {
    /// Размер текста.
    @Binding var textSize: ReadingTextSize
    /// «Высокий контраст».
    @Binding var contrast: Bool
    /// «Жирный текст».
    @Binding var bold: Bool

    /// Образец, размеры списком (крупной подписи тесно в сегменте) и два переключателя.
    var body: some View {
        Section {
            Text(L10n.Settings.readingSample)
                .inlyFont(.body)
                .foregroundStyle(InlyColor.textPrimary)
            Picker(L10n.Settings.readingSize, selection: $textSize) {
                ForEach(ReadingTextSize.allCases, id: \.self) { Text($0.title).tag($0) }
            }
            .pickerStyle(.inline)
            .labelsHidden()
            .accessibilityIdentifier("reading.size")
            VStack(alignment: .leading, spacing: InlySpacing.xxs) {
                Toggle(L10n.Settings.readingContrast, isOn: $contrast)
                    .tint(InlyColor.accent)
                    .accessibilityIdentifier("reading.contrast")
                InlyHintText(text: L10n.Settings.readingContrastHint)
            }
            Toggle(L10n.Settings.readingBold, isOn: $bold)
                .tint(InlyColor.accent)
                .accessibilityIdentifier("reading.bold")
        } header: {
            Text(L10n.Settings.readingSize).foregroundStyle(InlyColor.textSecondary)
        }
    }
}

/// Подпись размера.
private extension ReadingTextSize {
    /// Название варианта.
    var title: String {
        switch self {
        case .system: return L10n.Settings.readingSizeSystem
        case .large: return L10n.Settings.readingSizeLarge
        case .huge: return L10n.Settings.readingSizeHuge
        }
    }
}
