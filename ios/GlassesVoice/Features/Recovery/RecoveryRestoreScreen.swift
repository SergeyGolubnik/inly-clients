//
//  RecoveryRestoreScreen.swift
//  Inly · Резервная фраза · Восстановление
//
//  Что делает: экран восстановления учётной записи — 12 полей с номерами (вставка всей фразы разносится по полям),
//  подсказка слов, ошибки по проверке на телефоне, «Восстановить» и шаг «Аккаунт восстановлен» с итогом возврата
//  переписки из копии и кнопками «Записать новую» и «Позже».
//  Зачем: при первом входе на новом телефоне 12 слов возвращают учётную запись (C-0050, ADR-069), а включённая копия —
//  и переписку (C-0065, ADR-070).
//  Связи: RecoveryRestoreViewModel, RecoveryCreateScreen (новая фраза после восстановления), ChatBackup
//  (итог возврата переписки), AppModalsModifier (показ поверх онбординга). Аналог на Android — RecoveryRestoreScreen.kt.
//

import SwiftUI

/// Экран восстановления по фразе.
struct RecoveryRestoreScreen: View {
    /// Состояние и команды восстановления.
    @State private var viewModel: RecoveryRestoreViewModel
    /// Копия переписки: итог возврата после восстановления; nil — не показываем (превью и тесты).
    private let backup: ChatBackup?
    /// Онбординг завершён: «Позже» или фраза записана.
    private let onFinish: () -> Void
    /// Поле в фокусе: под ним подсказка слов.
    @FocusState private var focusedField: Int?

    /// Экран поверх готовой модели; `backup` — копия переписки для строки итога.
    init(viewModel: RecoveryRestoreViewModel, backup: ChatBackup? = nil, onFinish: @escaping () -> Void) {
        _viewModel = State(initialValue: viewModel)
        self.backup = backup
        self.onFinish = onFinish
    }

    /// Поля фразы или шаг «Аккаунт восстановлен».
    var body: some View {
        @Bindable var viewModel = viewModel
        return NavigationStack {
            ScrollView {
                if viewModel.isDone {
                    done
                } else {
                    form
                }
            }
            .contentMargins(.horizontal, InlySpacing.screenSide, for: .scrollContent)
            .padding(.vertical, InlySpacing.screenPadding)
            .background(InlyColor.screenBackground)
            .navigationTitle(L10n.Recovery.restoreTitle)
            .navigationBarTitleDisplayMode(.inline)
            // Вводимые слова — под заглушкой при записи экрана и в переключателе приложений.
        }
        // Новая фраза после восстановления — тот же поток создания, что в Настройках.
        .fullScreenCover(isPresented: Binding(get: { viewModel.isCreating },
                                              set: { shown in if !shown { _ = viewModel.finishCreate() } })) {
            RecoveryCreateScreen(viewModel: viewModel.create) {
                if viewModel.finishCreate() { onFinish() }
            }
        }
    }

    /// Двенадцать полей, подсказка слов и «Восстановить».
    private var form: some View {
        VStack(alignment: .leading, spacing: InlySpacing.l) {
            Text(L10n.Recovery.restoreIntro)
                .inlyFont(.body)
                .foregroundStyle(InlyColor.secondaryStyle)
            LazyVGrid(columns: Array(repeating: GridItem(.flexible(), spacing: InlySpacing.s), count: 2),
                      spacing: InlySpacing.s) {
                ForEach(Array(viewModel.words.indices), id: \.self) { index in
                    wordField(index: index)
                }
            }
            if let focusedField, let hint = viewModel.suggestion(at: focusedField) {
                InlyHintText(text: hint)
            }
            if let message = viewModel.message {
                InlyStatusText(text: message, kind: .warning)
            }
            Button(L10n.Recovery.restoreActionRestore) {
                Task { await viewModel.restore() }
            }
            .buttonStyle(.inlyPrimary(.tall))
            .frame(maxWidth: InlySize.controlWidth)
            .disabled(viewModel.isBusy)
            if viewModel.isBusy {
                ProgressView()
            }
        }
        .inlyReadableWidth()
    }

    /// Аккаунт восстановлен: итог возврата переписки, записать новую фразу или позже.
    private var done: some View {
        VStack(alignment: .leading, spacing: InlySpacing.l) {
            Text(L10n.Recovery.restoreDoneTitle)
                .inlyFont(.sheetTitle)
            Text(L10n.Recovery.restoreDoneText)
                .inlyFont(.body)
                .foregroundStyle(InlyColor.secondaryStyle)
            if let backup { restoreStatus(backup) }
            Button(L10n.Recovery.restoreActionNewPhrase) { viewModel.startCreate() }
                .buttonStyle(.inlyPrimary(.tall))
                .frame(maxWidth: InlySize.controlWidth)
            Button(L10n.Recovery.restoreActionLater, action: onFinish)
                .buttonStyle(.inlyQuiet)
        }
        .inlyReadableWidth()
    }

    /// Итог возврата переписки из копии: идёт, сколько вернулось сообщений или почему нет.
    @ViewBuilder
    private func restoreStatus(_ backup: ChatBackup) -> some View {
        if backup.running, backup.restored == nil {
            HStack(spacing: InlySpacing.s) {
                ProgressView()
                Text(L10n.Backup.restoreRunning)
                    .inlyFont(.body)
                    .foregroundStyle(InlyColor.secondaryStyle)
            }
        } else if let restored = backup.restored {
            switch restored {
            case .imported(let messages, _):
                Text(L10n.Backup.restoreDone(messages))
                    .inlyFont(.body)
            case .notFound:
                Text(L10n.Backup.restoreNotFound)
                    .inlyFont(.body)
                    .foregroundStyle(InlyColor.secondaryStyle)
            case .wrongPhrase, .corrupt:
                InlyStatusText(text: L10n.Backup.restoreFailed, kind: .warning)
            case .noAccess:
                InlyStatusText(text: L10n.Backup.restoreNoAccess, kind: .warning)
            case .noPhraseKey:
                EmptyView()
            }
        }
    }

    /// Поле слова с номером; поле с ошибкой — красной обводкой.
    private func wordField(index: Int) -> some View {
        HStack(spacing: InlySpacing.s) {
            Text("\(index + 1)")
                .inlyFont(.caption2)
                .foregroundStyle(InlyColor.textSecondary)
                .frame(minWidth: InlySize.iconColumn, alignment: .trailing)
            TextField(L10n.Recovery.restorePlaceholder, text: $viewModel.words[index])
                .inlyFont(.body)
                .textInputAutocapitalization(.never)
                .autocorrectionDisabled(true)
                // Слова BIP39 английские: латинская клавиатура и при русской раскладке.
                .keyboardType(.asciiCapable)
                .submitLabel(.next)
                .focused($focusedField, equals: index)
                // «Далее» ведёт к следующему слову, после последнего клавиатура закрывается (ERR-0394).
                .onSubmit { focusedField = index + 1 < viewModel.words.count ? index + 1 : nil }
                .onChange(of: viewModel.words[index]) { viewModel.wordChanged(at: index) }
        }
        .padding(InlySpacing.sm)
        .background(InlyColor.surfaceCard, in: RoundedRectangle(cornerRadius: InlyRadius.banner))
        .overlay(RoundedRectangle(cornerRadius: InlyRadius.banner)
            .stroke(viewModel.errorField == index ? InlyColor.error : InlyColor.surfaceCardStroke))
    }
}

#if DEBUG
#Preview("Восстановление по фразе") {
    RecoveryRestoreScreen(viewModel: RecoveryRestoreViewModel(provider: RecoveryPreviewProvider()), onFinish: {})
}
#endif
