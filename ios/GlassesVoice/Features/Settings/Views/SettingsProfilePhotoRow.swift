//
//  SettingsProfilePhotoRow.swift
//  Inly · Настройки · Подвью
//
//  Что делает: строка «Фото профиля» в разделе «Общение»: круг с фото (или инициалами), «Выбрать фото» (галерея),
//  «Удалить фото», пояснение «кто видит» и ошибка.
//  Зачем: план 2026-10-15-user-avatar (владелец 15.10).
//  Связи: ProfilePhotoViewModel, InlyAvatar, SettingsCommunicationSection, SettingsScreen.
//

import PhotosUI
import SwiftUI

/// Строка «Фото профиля».
struct SettingsProfilePhotoRow: View {
    /// Модель строки.
    @State private var viewModel: ProfilePhotoViewModel

    /// Строка поверх готовой модели.
    init(viewModel: ProfilePhotoViewModel) {
        _viewModel = State(initialValue: viewModel)
    }

    /// Фото, кнопки и пояснение.
    var body: some View {
        VStack(alignment: .leading, spacing: InlySpacing.s) {
            HStack(spacing: InlySpacing.m) {
                InlyAvatar(initials: viewModel.initials, size: InlySize.avatarLarge, image: viewModel.image)
                    .overlay { if viewModel.isBusy { ProgressView() } }
                VStack(alignment: .leading, spacing: InlySpacing.s) {
                    Text(L10n.Communication.settingsPhoto).inlyFont(.bodyEmphasized)
                    PhotosPicker(selection: $viewModel.pickerItem, matching: .images) {
                        Label(L10n.Communication.settingsPhotoChoose, sova: InlySymbol.photo)
                    }
                    .buttonStyle(.inlyQuiet)
                    .disabled(viewModel.isBusy)
                    if viewModel.canRemove {
                        Button(role: .destructive) { Task { await viewModel.remove() } } label: {
                            Label(L10n.Communication.settingsPhotoRemove, sova: InlySymbol.delete)
                        }
                        .buttonStyle(.inlyQuiet)
                        .disabled(viewModel.isBusy)
                    }
                }
            }
            if let error = viewModel.errorText { InlyStatusText(text: error, kind: .warning) }
            InlyHintText(text: L10n.Communication.settingsPhotoFooter)
        }
    }
}

#if DEBUG
#Preview("Фото профиля") {
    // Контейнер превью.
    let container = AppContainer.preview()
    Form {
        SettingsProfilePhotoRow(viewModel: ProfilePhotoViewModel(container: container))
    }
    .preferredColorScheme(.dark)
}
#endif
