//
//  RecoveryCreateScreen.swift
//  Inly · Резервная фраза · Создание
//
//  Что делает: поток создания фразы на весь экран — пояснение, 12 слов сеткой с номерами, проверка трёх случайных
//  слов и «Готово»; на шагах со словами содержимое закрыто заглушкой при записи экрана и в фоне.
//  Зачем: C-0050, ADR-069 — человек записывает фразу на бумаге и подтверждает, что записал, прежде чем сервер узнает
//  о фразе; слова живут только в модели и стираются при уходе.
//  Связи: RecoveryCreateViewModel, RecoveryWordCover, SettingsScreen (поток из Настроек), RecoveryRestoreScreen
//  («Записать новую»). Аналог на Android — RecoveryCreateScreen.kt.
//

import SwiftUI

/// Экран создания резервной фразы.
struct RecoveryCreateScreen: View {
    /// Состояние и шаги потока.
    @Bindable var viewModel: RecoveryCreateViewModel
    /// Закрыть поток; слова стирает вызывающий.
    let onClose: () -> Void

    /// Шаг потока и «Отмена» в шапке.
    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: InlySpacing.xl) {
                    switch viewModel.step {
                    case .intro:
                        intro
                    case .words:
                        words
                    case .check:
                        check
                    case .done:
                        done
                    }
                }
                .padding(.vertical, InlySpacing.screenPadding)
                .inlyReadableWidth()
            }
            .contentMargins(.horizontal, InlySpacing.screenSide, for: .scrollContent)
            .background(InlyColor.screenBackground)
            .overlay { RecoveryWordCover(isActive: viewModel.isProtected) }
            .navigationTitle(L10n.Recovery.createTitle)
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                if viewModel.step != .done {
                    ToolbarItem(placement: .cancellationAction) {
                        Button(L10n.Common.actionCancel, action: onClose)
                    }
                }
            }
        }
    }

    /// Шаг 1: зачем нужны 12 слов.
    private var intro: some View {
        VStack(alignment: .leading, spacing: InlySpacing.l) {
            Text(L10n.Recovery.createIntroTitle)
                .inlyFont(.sheetTitle)
            Text(L10n.Recovery.createIntroText)
                .inlyFont(.body)
                .foregroundStyle(InlyColor.secondaryStyle)
            Button(L10n.Common.actionNext) { viewModel.showWords() }
                .buttonStyle(.inlyPrimary(.tall))
                .frame(maxWidth: InlySize.controlWidth)
        }
    }

    /// Шаг 2: двенадцать слов сеткой с номерами.
    private var words: some View {
        VStack(alignment: .leading, spacing: InlySpacing.l) {
            Text(L10n.Recovery.createWordsTitle)
                .inlyFont(.sheetTitle)
            Text(L10n.Recovery.createWordsText)
                .inlyFont(.body)
                .foregroundStyle(InlyColor.secondaryStyle)
            LazyVGrid(columns: Array(repeating: GridItem(.flexible(), spacing: InlySpacing.s), count: 2),
                      spacing: InlySpacing.s) {
                ForEach(Array(viewModel.words.enumerated()), id: \.offset) { index, word in
                    wordCell(number: index + 1, word: word)
                }
            }
            Button(L10n.Common.actionNext) { viewModel.showCheck() }
                .buttonStyle(.inlyPrimary(.tall))
                .frame(maxWidth: InlySize.controlWidth)
        }
    }

    /// Шаг 3: проверка трёх случайных слов с подсказками словаря.
    private var check: some View {
        VStack(alignment: .leading, spacing: InlySpacing.l) {
            Text(L10n.Recovery.createCheckTitle)
                .inlyFont(.sheetTitle)
            Text(L10n.Recovery.createCheckText(viewModel.checkIndexesText))
                .inlyFont(.body)
                .foregroundStyle(InlyColor.secondaryStyle)
            ForEach(Array(viewModel.checkIndexes.enumerated()), id: \.offset) { slot, index in
                InlyTextField(title: L10n.Recovery.restoreWord(index + 1),
                              text: $viewModel.entries[slot],
                              prompt: L10n.Recovery.createCheckPlaceholder,
                              footnote: viewModel.suggestion(at: slot))
                    // Слова BIP39 английские: латинская клавиатура, без заглавных и автоисправления.
                    .keyboardType(.asciiCapable)
                    .textInputAutocapitalization(.never)
                    .autocorrectionDisabled(true)
            }
            if let message = viewModel.message {
                InlyStatusText(text: message, kind: .warning)
            }
            Button(L10n.Recovery.createActionSubmit) {
                Task { await viewModel.submit() }
            }
            .buttonStyle(.inlyPrimary(.tall))
            .frame(maxWidth: InlySize.controlWidth)
            .disabled(viewModel.isBusy)
        }
    }

    /// Шаг 4: фраза создана.
    private var done: some View {
        VStack(alignment: .leading, spacing: InlySpacing.l) {
            Text(L10n.Recovery.createDoneTitle)
                .inlyFont(.sheetTitle)
            Text(L10n.Recovery.createDoneText)
                .inlyFont(.body)
                .foregroundStyle(InlyColor.secondaryStyle)
            Button(L10n.Common.actionDone, action: onClose)
                .buttonStyle(.inlyPrimary(.tall))
                .frame(maxWidth: InlySize.controlWidth)
        }
    }

    /// Слово фразы с номером в карточке.
    private func wordCell(number: Int, word: String) -> some View {
        HStack(spacing: InlySpacing.s) {
            Text("\(number)")
                .inlyFont(.caption)
                .foregroundStyle(InlyColor.textSecondary)
            Text(word)
                .inlyFont(.body)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .inlyCard()
    }
}

#if DEBUG
#Preview("Создание фразы") {
    RecoveryCreateScreen(viewModel: RecoveryCreateViewModel(provider: RecoveryPreviewProvider()), onClose: {})
}
#endif
