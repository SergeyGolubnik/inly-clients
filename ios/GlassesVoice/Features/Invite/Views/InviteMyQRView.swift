//
//  InviteMyQRView.swift
//  Inly · Приглашение · Подвью
//
//  Что делает: вкладка «Мой QR» — «Как вас называть?» (один раз), своё фото и имя, QR и код «XXXX-XXXX»,
//  «Поделиться ссылкой», подсказка «Контакты привязаны к этому iPhone».
//  Зачем: собеседник сканирует камерой iPhone или получает ссылку в мессенджере (план §5 сценарий 4).
//  Связи: InviteViewModel, InlyTextField, InlyQRCode, InlyHintText, InviteSheet.
//

import SwiftUI

/// «Мой QR».
struct InviteMyQRView: View {
    /// Модель листа.
    @Bindable var viewModel: InviteViewModel

    /// Имя или QR с кнопками.
    var body: some View {
        if viewModel.asksName {
            InlyTextField(title: L10n.Invite.nameTitle, text: $viewModel.displayName, prompt: L10n.Invite.namePrompt,
                          footnote: L10n.Invite.nameFootnote) { Task { await viewModel.confirmName() } }
            Button(L10n.Invite.nameContinue) { Task { await viewModel.confirmName() } }
                .buttonStyle(.inlyPrimary(.wide))
        } else {
            VStack(spacing: InlySpacing.m) {
                // Кто приглашает: фото и имя — как увидит собеседник (Ф9c часть 2).
                InlyAvatar(initials: viewModel.myInitials, size: InlySize.avatarLarge, image: viewModel.myPhoto)
                    .accessibilityHidden(true)
                if !viewModel.displayName.isEmpty {
                    Text(viewModel.displayName).inlyFont(.headline)
                }
                if let ticket = viewModel.ticket {
                    InlyQRCode(text: ticket.url.absoluteString, accessibilityLabel: L10n.Invite.myQRLabel)
                    if let code = viewModel.codeText {
                        Text(code).inlyFont(.headline).monospaced().textSelection(.enabled)
                    }
                } else {
                    ProgressView(L10n.Invite.myQRLoading)
                }
                InlyHintText(text: L10n.Invite.myQRHint, alignment: .center)
            }
            .frame(maxWidth: .infinity)
            Button(action: viewModel.share) { Label(L10n.Invite.shareLink, sova: InlySymbol.share) }
                .buttonStyle(.inlyPrimary(.wide))
                .disabled(viewModel.ticket == nil)
                .accessibilityIdentifier(AccessibilityID.inviteShareLink)
            Button(L10n.Invite.listOpen) { viewModel.openInviteList() }
                .buttonStyle(.inlySecondary(fullWidth: true))
            if viewModel.canSendToContact {
                Button(action: viewModel.sendToContact) { Label(L10n.Invite.sendToContact, sova: InlySymbol.contacts) }
                    .buttonStyle(.inlySecondary(fullWidth: true))
                    .background {
                        InlyContactMessageSender(isPresented: $viewModel.showsContactSender, text: viewModel.contactMessageText,
                                                 onComplete: viewModel.contactMessageFinished)
                            .hidden()
                    }
            }
            InlyHintText(text: L10n.Invite.tiedToPhone)
        }
    }
}

#if DEBUG
#Preview("Мой QR") {
    // Контейнер превью.
    let container = AppContainer.preview()
    InviteMyQRView(viewModel: InviteViewModel(container: container))
        .inlyPreviewCanvas()
}
#endif
