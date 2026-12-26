//
//  LinkedDevicesScreen.swift
//  Inly · Настройки · «Связанные устройства»
//
//  Что делает: страница Настройки → «Связанные устройства»: список устройств учётной записи («Этот телефон» и
//  привязанные — имя, «Привязано <дата>», «Был в сети <дата>», «Отвязать» с вопросом), «Привязать устройство»
//  (лист со сканером QR, подсказка «Открой Inly на компьютере и наведи камеру на QR-код») и отказ сервера над списком.
//  Зачем: компьютер входит в Inly только с телефона (C-0040, ADR-055), а отвязать его человек может здесь же.
//  Связи: LinkedDevicesViewModel, QRScannerPreview, SettingsCommunicationSection (вход), L10n.
//

import SwiftUI

/// Экран «Связанные устройства».
struct LinkedDevicesScreen: View {
    /// Модель экрана.
    @State private var viewModel: LinkedDevicesViewModel

    /// Экран поверх готовой модели.
    init(viewModel: LinkedDevicesViewModel) {
        _viewModel = State(initialValue: viewModel)
    }

    /// Список устройств, привязка и вопрос об отвязке.
    var body: some View {
        Form {
            if let error = viewModel.errorText {
                Section {
                    InlyStatusText(text: error, kind: .warning)
                }
            }
            Section {
                ForEach(viewModel.rows) { row in
                    deviceRow(row)
                }
            } footer: {
                Text(L10n.LinkedDevices.footer).foregroundStyle(InlyColor.textSecondary)
            }
            Section {
                Button {
                    viewModel.startScan()
                } label: {
                    Label(L10n.LinkedDevices.link, sova: InlySymbol.qrScan)
                }
                .disabled(!viewModel.canLink)
            }
        }
        .inlyFormBackdrop()
        .navigationTitle(L10n.LinkedDevices.title)
        .navigationBarTitleDisplayMode(.inline)
        .task { await viewModel.refresh() }
        .refreshable { await viewModel.refresh() }
        .confirmationDialog(unlinkTitle, isPresented: unlinkConfirmation, titleVisibility: .visible,
                            presenting: viewModel.unlinkTarget) { row in
            Button(L10n.LinkedDevices.unlink, role: .destructive) { Task { await viewModel.unlinkConfirmed(row) } }
            Button(L10n.Common.actionCancel, role: .cancel, action: viewModel.cancelUnlink)
        } message: { _ in
            Text(L10n.LinkedDevices.unlinkConfirm)
        }
        .sheet(isPresented: $viewModel.isScanning) {
            scannerSheet
        }
    }

    /// Вопрос «Отвязать <имя>?».
    private var unlinkTitle: String {
        L10n.LinkedDevices.unlinkConfirmTitle(viewModel.unlinkTarget?.title ?? "")
    }

    /// Вопрос открыт, пока выбрано устройство (ERR-0022: устройство берётся из `presenting`, не из модели).
    private var unlinkConfirmation: Binding<Bool> {
        Binding(get: { viewModel.unlinkTarget != nil },
                set: { shown in if !shown { viewModel.cancelUnlink() } })
    }

    /// Строка устройства: символ, имя, даты; у привязанного — «Отвязать».
    private func deviceRow(_ row: LinkedDevicesViewModel.Row) -> some View {
        HStack(alignment: .top, spacing: InlySpacing.s) {
            Image(sova: row.symbol)
                .foregroundStyle(InlyColor.accent)
                .accessibilityHidden(true)
            VStack(alignment: .leading, spacing: InlySpacing.xxs) {
                Text(row.title)
                    .foregroundStyle(InlyColor.primaryStyle)
                if let linkedAt = row.linkedAtText {
                    InlyHintText(text: linkedAt, kind: .meta)
                }
                if let lastSeen = row.lastSeenText {
                    InlyHintText(text: lastSeen, kind: .meta)
                }
            }
            Spacer(minLength: InlySpacing.s)
            if row.canUnlink {
                Button(L10n.LinkedDevices.unlink) { viewModel.askUnlink(row) }
                    .buttonStyle(.inlyQuiet)
            }
        }
    }

    /// Лист со сканером QR: окно камеры (или подсказка, как её разрешить) и подсказка, куда навести телефон.
    private var scannerSheet: some View {
        NavigationStack {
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
                        Button(L10n.LinkedDevices.openSettings, action: viewModel.openSettings)
                            .buttonStyle(.inlyQuiet)
                    case .unknown:
                        ProgressView()
                            .frame(maxWidth: .infinity, minHeight: InlySize.qrScanner)
                    }
                } footer: {
                    Text(L10n.LinkedDevices.scanHint).foregroundStyle(InlyColor.textSecondary)
                }
            }
            .inlyFormBackdrop()
            .navigationTitle(L10n.LinkedDevices.link)
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button(L10n.Common.actionCancel, action: viewModel.stopScan)
                }
            }
            .task { await viewModel.startScanner() }
            .onDisappear(perform: viewModel.stopScan)
        }
    }
}

#if DEBUG
#Preview("Связанные устройства") {
    // Контейнер превью.
    let container = AppContainer.preview()
    NavigationStack {
        LinkedDevicesScreen(viewModel: LinkedDevicesViewModel(container: container))
    }
}

#Preview("Связанные устройства · тёмная") {
    // Контейнер превью.
    let container = AppContainer.preview()
    NavigationStack {
        LinkedDevicesScreen(viewModel: LinkedDevicesViewModel(container: container))
    }
    .preferredColorScheme(.dark)
}
#endif
