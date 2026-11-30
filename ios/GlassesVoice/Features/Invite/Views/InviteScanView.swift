//
//  InviteScanView.swift
//  Inly · Приглашение · Подвью
//
//  Что делает: вкладка «Сканировать» — окно камеры (или подсказка, как разрешить камеру), подсказка и ручной ввод
//  кода «XXXX-XXXX» с кнопкой «Добавить».
//  Зачем: добавить контакт по QR собеседника или по коду со страницы-приглашения (план §5 сценарий 4).
//  Связи: InviteViewModel, QRScannerPreview, InlyTextField, InlyHintText, InviteSheet, AccessibilityID.
//

import SwiftUI

/// «Сканировать».
struct InviteScanView: View {
    /// Модель листа.
    @Bindable var viewModel: InviteViewModel

    /// Камера, подсказка, ручной код.
    var body: some View {
        VStack(alignment: .leading, spacing: InlySpacing.l) {
            switch viewModel.cameraAccess {
            case .granted:
                QRScannerPreview(session: viewModel.scanner.session)
                    .frame(height: InlySize.qrScanner)
                    .clipShape(RoundedRectangle(cornerRadius: InlyRadius.card))
                    .accessibilityHidden(true)
                InlyHintText(text: L10n.Invite.scanHint, alignment: .center)
            case .denied:
                InlyHintText(text: L10n.Invite.scanCameraDenied)
            case .unknown:
                ProgressView().frame(maxWidth: .infinity, minHeight: InlySize.qrScanner)
            }
            InlyTextField(title: L10n.Invite.scanManualTitle, text: $viewModel.manualCode, prompt: L10n.Invite.scanCodePlaceholder, isCode: true) {
                Task { await viewModel.addByCode() }
            }
            .accessibilityIdentifier(AccessibilityID.inviteCodeField)
            Button(L10n.Invite.scanAdd) { Task { await viewModel.addByCode() } }
                .buttonStyle(.inlyPrimary(.wide))
                .disabled(!viewModel.canAddByCode)
                .accessibilityIdentifier(AccessibilityID.inviteAddByCode)
        }
    }
}

#if DEBUG
#Preview("Сканировать") {
    // Контейнер превью.
    let container = AppContainer.preview()
    InviteScanView(viewModel: InviteViewModel(container: container))
        .inlyPreviewCanvas()
}
#endif
