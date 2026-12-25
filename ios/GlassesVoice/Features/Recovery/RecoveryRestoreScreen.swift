//
//  RecoveryRestoreScreen.swift
//  Inly · Резервная фраза · Восстановление
//
//  Что делает: экран восстановления учётной записи — одно поле на всю фразу,
//  ошибки по проверке на телефоне, «Восстановить» и шаг «Аккаунт восстановлен» с итогом возврата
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
    /// Аккаунты, найденные без фразы; пусто — обычная форма с фразой (C-0125).
    private let found: [AutoKey]
    /// «Начать заново»: найденный аккаунт не нужен.
    private let onSkip: () -> Void
    /// Онбординг завершён: «Позже» или фраза записана.
    private let onFinish: () -> Void

    /// Экран поверх готовой модели; `backup` — копия переписки для строки итога.
    init(viewModel: RecoveryRestoreViewModel, backup: ChatBackup? = nil, found: [AutoKey] = [],
         onSkip: @escaping () -> Void = {}, onFinish: @escaping () -> Void) {
        _viewModel = State(initialValue: viewModel)
        self.backup = backup
        self.found = found
        self.onSkip = onSkip
        self.onFinish = onFinish
    }

    /// Поля фразы или шаг «Аккаунт восстановлен».
    var body: some View {
        @Bindable var viewModel = viewModel
        return NavigationStack {
            ScrollView {
                if viewModel.isDone {
                    done
                } else if !found.isEmpty {
                    returnForm
                } else {
                    form
                }
            }
            .contentMargins(.horizontal, InlySpacing.screenSide, for: .scrollContent)
            .padding(.vertical, InlySpacing.screenPadding)
            .background(InlyColor.screenBackground)
            .navigationTitle(found.isEmpty ? L10n.Recovery.restoreTitle : L10n.Recovery.autoTitle)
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

    /// Поле фразы и «Восстановить».
    private var form: some View {
        VStack(alignment: .leading, spacing: InlySpacing.l) {
            Text(L10n.Recovery.restoreIntro)
                .inlyFont(.body)
                .foregroundStyle(InlyColor.secondaryStyle)
            phraseField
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

    /// Аккаунт нашёлся сам: возвращается одним нажатием (C-0125, ADR-114).
    private var returnForm: some View {
        VStack(alignment: .leading, spacing: InlySpacing.l) {
            Text(L10n.Recovery.autoMessage)
                .inlyFont(.body)
                .foregroundStyle(InlyColor.secondaryStyle)
            if let message = viewModel.message {
                InlyStatusText(text: message, kind: .warning)
            }
            // Обычно аккаунт один; имя в кнопке нужно, чтобы различить несколько.
            ForEach(found) { key in
                Button(key.name.isEmpty ? L10n.Recovery.autoAction : L10n.Recovery.autoActionNamed(key.name)) {
                    Task { await viewModel.returnAccount(key) }
                }
                .buttonStyle(.inlyPrimary(.tall))
                .frame(maxWidth: InlySize.controlWidth)
                .disabled(viewModel.isBusy)
            }
            if viewModel.isBusy {
                ProgressView()
            } else {
                Button(L10n.Recovery.autoSkip, action: onSkip)
                    .buttonStyle(.inlyQuiet)
            }
        }
        .inlyReadableWidth()
    }

    /// Аккаунт восстановлен: итог возврата переписки, записать новую фразу или позже.
    private var done: some View {
        VStack(alignment: .leading, spacing: InlySpacing.l) {
            Text(L10n.Recovery.restoreDoneTitle)
                .inlyFont(.sheetTitle)
            Text(viewModel.isAutomatic ? L10n.Recovery.autoDone : L10n.Recovery.restoreDoneText)
                .inlyFont(.body)
                .foregroundStyle(InlyColor.secondaryStyle)
            if let backup { restoreStatus(backup) }
            if viewModel.isAutomatic {
                Button(L10n.Recovery.autoFinish, action: onFinish)
                    .buttonStyle(.inlyPrimary(.tall))
                    .frame(maxWidth: InlySize.controlWidth)
            } else {
                Button(L10n.Recovery.restoreActionNewPhrase) { viewModel.startCreate() }
                    .buttonStyle(.inlyPrimary(.tall))
                    .frame(maxWidth: InlySize.controlWidth)
                Button(L10n.Recovery.restoreActionLater, action: onFinish)
                    .buttonStyle(.inlyQuiet)
            }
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

    /// Одно поле на всю фразу; с ошибкой — красной обводкой.
    private var phraseField: some View {
        TextField(L10n.Recovery.restorePlaceholder, text: $viewModel.phrase, axis: .vertical)
            .inlyFont(.body)
            .lineLimit(3...6)
            .textInputAutocapitalization(.never)
            .autocorrectionDisabled(true)
            // Слова BIP39 английские: латинская клавиатура и при русской раскладке.
            .keyboardType(.asciiCapable)
            .onChange(of: viewModel.phrase) { viewModel.phraseChanged() }
            .padding(InlySpacing.sm)
            .background(InlyColor.surfaceCard, in: RoundedRectangle(cornerRadius: InlyRadius.banner))
            .overlay(RoundedRectangle(cornerRadius: InlyRadius.banner)
                .stroke(viewModel.message != nil ? InlyColor.error : InlyColor.surfaceCardStroke))
    }
}

#if DEBUG
#Preview("Восстановление по фразе") {
    RecoveryRestoreScreen(viewModel: RecoveryRestoreViewModel(provider: RecoveryPreviewProvider()), onFinish: {})
}
#endif
