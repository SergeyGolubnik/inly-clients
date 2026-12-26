//
//  TransferSendScreen.swift
//  Inly · Перенос на новый телефон · Старый телефон
//
//  Что делает: лист старого телефона — пояснение и «Сканировать код», камера с подсказками доступа, вопрос
//  «Перенести учётную запись?», ход переноса с индикатором и итог «Перенесено» с кнопкой «Стереть данные на этом
//  телефоне»; отказы показываются словами с «Сканировать снова» и «Отмена».
//  Зачем: сменил телефон — учётная запись и переписка переезжают по QR, а этот телефон выходит из неё (C-0065,
//  ADR-070); стирание — только по решению человека.
//  Связи: TransferSendViewModel, QRScannerPreview, SettingsScreen (вход листом), L10n.Transfer.
//  Аналог на Android — TransferSendScreen.kt.
//

import SwiftUI
import UIKit

/// Экран отправки учётной записи со старого телефона.
struct TransferSendScreen: View {
    /// Состояние и команды старого телефона.
    @State private var viewModel: TransferSendViewModel
    /// Закрыть экран.
    @Environment(\.dismiss) private var dismiss

    /// Экран поверх готовой модели.
    init(viewModel: TransferSendViewModel) {
        _viewModel = State(initialValue: viewModel)
    }

    /// Шаг старого телефона и вопрос перед переносом.
    var body: some View {
        NavigationStack {
            content
                .background(InlyColor.screenBackground)
                .navigationTitle(navigationTitle)
                .navigationBarTitleDisplayMode(.inline)
                .toolbar {
                    if viewModel.step == .scanning {
                        ToolbarItem(placement: .cancellationAction) {
                            Button(L10n.Common.actionCancel, action: close)
                        }
                    }
                }
        }
        .interactiveDismissDisabled(viewModel.step == .sending)
        // Окно-вопрос, а не confirmationDialog: на iOS 26 тот над листом рисуется поповером без «Отмены».
        .alert(L10n.Transfer.confirmTitle, isPresented: confirmationShown) {
            Button(L10n.Transfer.confirmAction) { viewModel.confirmTransfer() }
            Button(L10n.Common.actionCancel, role: .cancel) { viewModel.cancelConfirmation() }
        } message: {
            Text(L10n.Transfer.confirmMessage)
        }
    }

    /// Заголовок по шагу.
    private var navigationTitle: String {
        switch viewModel.step {
        case .intro: return L10n.Transfer.settingsRow
        case .scanning, .confirming: return L10n.Transfer.scan
        case .sending: return L10n.Transfer.progressTitle
        case .sent: return L10n.Transfer.sentTitle
        }
    }

    /// Вопрос открыт, пока шаг «подтверждение» (ERR-0022: выбор — из действия вопроса, не из модели).
    private var confirmationShown: Binding<Bool> {
        Binding(get: { viewModel.step == .confirming },
                set: { shown in if !shown, viewModel.step == .confirming { viewModel.cancelConfirmation() } })
    }

    /// Содержимое шага.
    @ViewBuilder
    private var content: some View {
        switch viewModel.step {
        case .intro:
            introBlock
        case .scanning, .confirming:
            scannerBlock
        case .sending:
            sendingBlock
        case .sent:
            sentBlock
        }
    }

    /// Пояснение, отказ (если был) и «Сканировать код» / «Сканировать снова».
    private var introBlock: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: InlySpacing.l) {
                Text(L10n.Transfer.sendMessage)
                    .inlyFont(.body)
                    .foregroundStyle(InlyColor.secondaryStyle)
                if let text = viewModel.failureText {
                    InlyStatusText(text: text, kind: .warning)
                }
                Button(viewModel.failure == nil ? L10n.Transfer.scan : L10n.Transfer.scanAgain) {
                    viewModel.startScan()
                }
                .buttonStyle(.inlyPrimary(.tall))
                .frame(maxWidth: InlySize.controlWidth)
                Button(L10n.Common.actionCancel, action: close)
                    .buttonStyle(.inlyQuiet)
            }
            .padding(.vertical, InlySpacing.screenPadding)
            .inlyReadableWidth()
        }
        .contentMargins(.horizontal, InlySpacing.screenSide, for: .scrollContent)
    }

    /// Камера: окно превью (или подсказка, как разрешить камеру) и запуск сканера.
    private var scannerBlock: some View {
        Form {
            Section {
                switch viewModel.cameraAccess {
                case .granted:
                    QRScannerPreview(session: viewModel.scanner.session)
                        .frame(height: InlySize.qrScanner)
                        .clipShape(RoundedRectangle(cornerRadius: InlyRadius.card))
                        .listRowInsets(EdgeInsets())
                        .accessibilityHidden(true)
                case .denied:
                    InlyHintText(text: L10n.LinkedDevices.cameraDenied)
                    Button(L10n.LinkedDevices.openSettings, action: openSettings)
                        .buttonStyle(.inlyQuiet)
                case .unknown:
                    ProgressView()
                        .frame(maxWidth: .infinity, minHeight: InlySize.qrScanner)
                }
            } footer: {
                Text(L10n.Transfer.sendMessage).foregroundStyle(InlyColor.textSecondary)
            }
        }
        .inlyFormBackdrop()
        .task { await viewModel.startScanner() }
        .onDisappear { viewModel.stopScanner() }
    }

    /// Идёт перенос: «Переносим…» и строка этапа с индикатором, без отмены.
    private var sendingBlock: some View {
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
        .padding(.vertical, InlySpacing.screenPadding)
        .inlyReadableWidth()
        .frame(maxHeight: .infinity, alignment: .top)
    }

    /// «Перенесено» и стирание данных этого телефона; после стирания кнопка гаснет.
    private var sentBlock: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: InlySpacing.l) {
                Text(L10n.Transfer.sentTitle)
                    .inlyFont(.sheetTitle)
                Text(L10n.Transfer.sentMessage)
                    .inlyFont(.body)
                    .foregroundStyle(InlyColor.secondaryStyle)
                if viewModel.isErased {
                    InlyHintText(text: L10n.Transfer.erased)
                }
                Button(L10n.Transfer.erase, role: .destructive) {
                    viewModel.erase()
                }
                .buttonStyle(.inlyPrimary(.tall))
                .frame(maxWidth: InlySize.controlWidth)
                .disabled(viewModel.isErased)
            }
            .padding(.vertical, InlySpacing.screenPadding)
            .inlyReadableWidth()
        }
        .contentMargins(.horizontal, InlySpacing.screenSide, for: .scrollContent)
    }

    /// «Открыть настройки» при отказе камеры: страница Inly в Настройках iPhone.
    private func openSettings() {
        guard let url = URL(string: UIApplication.openSettingsURLString) else { return }
        UIApplication.shared.open(url)
    }

    /// Закрыть лист: камера и отправка гаснут.
    private func close() {
        viewModel.cancel()
        dismiss()
    }
}

#if DEBUG
#Preview("Перенос: старый телефон") {
    TransferSendScreen(viewModel: TransferSendViewModel(provider: TransferPreviewProvider(mode: .done)))
}
#endif
