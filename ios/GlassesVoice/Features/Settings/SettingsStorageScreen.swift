//
//  SettingsStorageScreen.swift
//  Inly · Настройки
//
//  Что делает: «Данные и хранилище»: автозагрузка фото, видео и документов (Wi‑Fi и сотовая / только Wi‑Fi / никогда),
//  пояснение (голосовые — всегда, файлы — только на телефонах), размер файлов на этом iPhone и «Удалить файлы».
//  Зачем: Ф9b — настройки «как в WhatsApp».
//  Связи: SettingsStorageViewModel, AutoDownloadRule+Display, SettingsCommunicationSection (вход).
//

import SwiftUI

/// Экран «Данные и хранилище».
struct SettingsStorageScreen: View {
    /// Модель экрана.
    @State private var viewModel: SettingsStorageViewModel

    /// Экран поверх готовой модели.
    init(viewModel: SettingsStorageViewModel) {
        _viewModel = State(initialValue: viewModel)
    }

    /// Правила, размер и очистка.
    var body: some View {
        Form {
            Section {
                rulePicker(L10n.Settings.storagePhotos, selection: $viewModel.photos)
                rulePicker(L10n.Settings.storageVideos, selection: $viewModel.videos)
                rulePicker(L10n.Settings.storageDocuments, selection: $viewModel.documents)
            } header: {
                Text(L10n.Settings.storageAutoDownload).foregroundStyle(InlyColor.textSecondary)
            } footer: {
                Text(L10n.Settings.storageFooter).foregroundStyle(InlyColor.textSecondary)
            }
            Section {
                LabeledContent(L10n.Settings.storageUsed, value: viewModel.usedText)
                Button(L10n.Settings.storageClear, role: .destructive) { viewModel.showsClearConfirmation = true }
            }
        }
        .inlyFormBackdrop()
        .navigationTitle(L10n.Settings.storageTitle)
        .navigationBarTitleDisplayMode(.inline)
        .onAppear(perform: viewModel.refresh)
        .confirmationDialog(L10n.Settings.storageClearConfirm, isPresented: $viewModel.showsClearConfirmation, titleVisibility: .visible) {
            Button(L10n.Settings.storageClear, role: .destructive, action: viewModel.clear)
            Button(L10n.Common.actionCancel, role: .cancel) {}
        }
    }

    /// Выбор правила автозагрузки.
    private func rulePicker(_ title: String, selection: Binding<AutoDownloadRule>) -> some View {
        Picker(title, selection: selection) {
            ForEach(AutoDownloadRule.allCases) { rule in Text(rule.title).tag(rule) }
        }
        .tint(InlyColor.accent)
    }
}

#if DEBUG
#Preview("Данные и хранилище") {
    // Контейнер превью.
    let container = AppContainer.preview()
    NavigationStack {
        SettingsStorageScreen(viewModel: SettingsStorageViewModel(container: container))
    }
}
#endif
