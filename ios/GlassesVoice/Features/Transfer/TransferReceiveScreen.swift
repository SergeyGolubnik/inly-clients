//
//  TransferReceiveScreen.swift
//  Inly · Перенос на новый телефон · Новый телефон
//
//  Что делает: экран нового телефона — заголовок, пояснение и крупный QR для старого телефона, ход переноса
//  («Переносим…» и строка этапа с индикатором), итог «Готово» (с перепиской или без) и отказы: «Код устарел» с новым
//  кодом, «Повторить» и «Отмена».
//  Зачем: сменил телефон (в том числе iPhone ↔ Android) — учётная запись и переписка переезжают по QR (C-0065,
//  ADR-070); экран только рисует состояние модели (ADR-0009).
//  Связи: TransferReceiveViewModel, InlyQRCode, AppModalsModifier (показ поверх онбординга), L10n.Transfer.
//  Аналог на Android — TransferReceiveScreen.kt.
//

import SwiftUI

/// Экран приёма учётной записи на новом телефоне.
struct TransferReceiveScreen: View {
    /// Состояние и команды приёма.
    @State private var viewModel: TransferReceiveViewModel
    /// «Продолжить» после успеха: закрыть экран и онбординг.
    private let onContinue: () -> Void
    /// Закрыть экран.
    @Environment(\.dismiss) private var dismiss

    /// Экран поверх готовой модели.
    init(viewModel: TransferReceiveViewModel, onContinue: @escaping () -> Void) {
        _viewModel = State(initialValue: viewModel)
        self.onContinue = onContinue
    }

    /// Заголовок шага, QR, ход, итог или отказ.
    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: InlySpacing.l) {
                    if viewModel.failure != nil {
                        failureBlock
                    } else if let imported = viewModel.historyImported {
                        doneBlock(imported: imported)
                    } else if viewModel.stage == .waitingScan {
                        waitingBlock
                    } else {
                        progressBlock
                    }
                }
                .padding(.vertical, InlySpacing.screenPadding)
                .inlyReadableWidth()
            }
            .contentMargins(.horizontal, InlySpacing.screenSide, for: .scrollContent)
            .background(InlyColor.screenBackground)
            .navigationTitle(navigationTitle)
            .navigationBarTitleDisplayMode(.inline)
        }
        .onAppear { viewModel.start() }
        .onDisappear { viewModel.cancel() }
        // Пока идёт передача, экран не закрывается: иначе учётная запись останется между телефонами.
        .interactiveDismissDisabled(viewModel.isMoving)
    }

    /// Заголовок по шагу: перенос, ход или итог.
    private var navigationTitle: String {
        if viewModel.isDone { return L10n.Transfer.doneTitle }
        if viewModel.isMoving { return L10n.Transfer.progressTitle }
        return L10n.Transfer.receiveTitle
    }

    /// Ждём старого телефона: пояснение, крупный QR и «Отмена».
    private var waitingBlock: some View {
        VStack(alignment: .leading, spacing: InlySpacing.l) {
            Text(L10n.Transfer.receiveMessage)
                .inlyFont(.body)
                .foregroundStyle(InlyColor.secondaryStyle)
            if let qr = viewModel.qr {
                InlyQRCode(text: qr, accessibilityLabel: L10n.Transfer.receiveTitle, side: InlySize.qrCode)
                    .frame(maxWidth: .infinity, alignment: .center)
            } else {
                ProgressView()
                    .frame(maxWidth: .infinity, alignment: .center)
            }
            Button(L10n.Common.actionCancel) { dismiss() }
                .buttonStyle(.inlyQuiet)
        }
    }

    /// Идёт перенос: «Переносим…» и строка этапа с индикатором, без отмены.
    private var progressBlock: some View {
        VStack(alignment: .leading, spacing: InlySpacing.l) {
            HStack(spacing: InlySpacing.s) {
                ProgressView()
                Text(L10n.Transfer.progressTitle)
                    .inlyFont(.sheetTitle)
            }
            if let text = viewModel.stageText {
                InlyHintText(text: text)
            }
        }
    }

    /// Готово: учётная запись и переписка на месте (или переписка не пришла) и «Продолжить».
    private func doneBlock(imported: Bool) -> some View {
        VStack(alignment: .leading, spacing: InlySpacing.l) {
            Text(L10n.Transfer.doneTitle)
                .inlyFont(.sheetTitle)
            Text(imported ? L10n.Transfer.doneMessage : L10n.Transfer.doneNoHistory)
                .inlyFont(.body)
                .foregroundStyle(InlyColor.secondaryStyle)
            Button(L10n.Transfer.continue, action: onContinue)
                .buttonStyle(.inlyPrimary(.tall))
                .frame(maxWidth: InlySize.controlWidth)
        }
    }

    /// Отказ: текст, «Показать новый код» у просроченного или «Повторить», и «Отмена».
    private var failureBlock: some View {
        VStack(alignment: .leading, spacing: InlySpacing.l) {
            InlyStatusText(text: viewModel.failureText ?? L10n.Transfer.failed, kind: .warning)
            Button(viewModel.failure == .expired ? L10n.Transfer.newQr : L10n.Transfer.retry) {
                viewModel.start()
            }
            .buttonStyle(.inlyPrimary(.tall))
            .frame(maxWidth: InlySize.controlWidth)
            Button(L10n.Common.actionCancel) { dismiss() }
                .buttonStyle(.inlyQuiet)
        }
    }
}

#if DEBUG
#Preview("Перенос: новый телефон ждёт QR") {
    TransferReceiveScreen(viewModel: TransferReceiveViewModel(provider: TransferPreviewProvider()), onContinue: {})
}

#Preview("Перенос: новый телефон готов") {
    TransferReceiveScreen(viewModel: TransferReceiveViewModel(provider: TransferPreviewProvider(mode: .done)),
                          onContinue: {})
}
#endif
