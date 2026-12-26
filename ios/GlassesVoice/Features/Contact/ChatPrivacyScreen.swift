//
//  ChatPrivacyScreen.swift
//  Inly · Контакт · Страница «Конфиденциальность в чатах»
//
//  Что делает: два переключателя с пояснениями «взаимно» — «Время посещения и „в сети“» и «Отчёты о прочтении»; пока
//  не загружено — неактивны; ошибка — текст и «Повторить».
//  Зачем: 2.0-B, Ф9c — Настройки → «Общение» → «Конфиденциальность в чатах», как в WhatsApp (вопрос 26).
//  Связи: ChatPrivacyViewModel, SettingsCommunicationSection, L10n.
//

import SwiftUI

/// Страница «Конфиденциальность в чатах».
struct ChatPrivacyScreen: View {
    /// Модель страницы.
    @State private var viewModel: ChatPrivacyViewModel

    /// Страница поверх готовой модели.
    init(viewModel: ChatPrivacyViewModel) {
        _viewModel = State(initialValue: viewModel)
    }

    /// Переключатели и ошибка.
    var body: some View {
        Form {
            if let error = viewModel.errorText {
                Section {
                    InlyStatusText(text: error, kind: .warning)
                    Button(L10n.Communication.actionRetry) { Task { await viewModel.load() } }
                }
            }
            Section {
                Toggle(isOn: Binding(get: { viewModel.lastSeen }, set: { on in Task { await viewModel.setLastSeen(on) } })) {
                    Label(L10n.Communication.settingsLastSeen, sova: InlySymbol.lastSeen)
                }
                .tint(InlyColor.accent)
            } footer: {
                Text(L10n.Communication.settingsLastSeenFooter).foregroundStyle(InlyColor.textSecondary)
            }
            Section {
                Toggle(isOn: Binding(get: { viewModel.readReceipts }, set: { on in Task { await viewModel.setReadReceipts(on) } })) {
                    Label(L10n.Communication.settingsReadReceipts, sova: InlySymbol.readReceipts)
                }
                .tint(InlyColor.accent)
            } footer: {
                Text(L10n.Communication.settingsReadReceiptsFooter).foregroundStyle(InlyColor.textSecondary)
            }
            // «Превью ссылок» — локальная настройка телефона (C-0053): работает и без ответа сервера.
            Section {
                Toggle(isOn: Binding(get: { viewModel.linkPreviews }, set: viewModel.setLinkPreviews)) {
                    Label(L10n.Settings.linkPreviews, sova: InlySymbol.link)
                }
                .tint(InlyColor.accent)
            } footer: {
                Text(L10n.Settings.linkPreviewsHint).foregroundStyle(InlyColor.textSecondary)
            }
            .disabled(false)
        }
        .disabled(!viewModel.isReady && viewModel.errorText == nil)
        .inlyFormBackdrop()
        .navigationTitle(L10n.Communication.settingsPrivacy)
        .task { await viewModel.load() }
    }
}

#if DEBUG
#Preview("Конфиденциальность в чатах") {
    NavigationStack {
        ChatPrivacyScreen(viewModel: ChatPrivacyViewModel(backend: StubMessagesBackend()))
    }
    .preferredColorScheme(.dark)
}
#endif
