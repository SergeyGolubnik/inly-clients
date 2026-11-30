//
//  ContactDetailSheet.swift
//  Inly · Контакт: карточка
//
//  Что делает: карточка контакта — аватар, имя, подпись; «Позвонить»; «Переименовать»,
//  «Сохранить в контакты» / «Убрать из контактов телефона», «Заблокировать» / «Разблокировать», «Пожаловаться»,
//  «Удалить контакт» с подтверждениями; листы набора, имени, жалобы, выбора контакта телефона.
//  Зачем: план «Общение» §5 сценарии 5 и 8 — всё про контакт в одном месте, звонок в 2 касания. Запись в Контакты
//  телефона (C-0018) — по кнопке, выбор «новый / к существующему» — confirmationDialog, состояние диалога во вью
//  (ERR-0022).
//  Связи: ContactDetailViewModel, CallSetupSheet, ContactNameSheet, PhoneContactPicker, InlySheetScaffold,
//  InlyAvatar, InlyActionRow; CommunicationScreen.
//

import ContactsUI
import SwiftUI

/// Карточка контакта.
struct ContactDetailSheet: View {
    /// Модель карточки.
    @State private var viewModel: ContactDetailViewModel
    /// Окно выбора «Новый контакт / Добавить к существующему» (C-0018); флаг живёт во вью (ERR-0022).
    @State private var showsPhoneSaveChoice = false
    /// Контейнер (лист набора создаёт свою модель).
    @Environment(AppContainer.self) private var container
    /// Закрыть лист.
    @Environment(\.dismiss) private var dismiss

    /// Карточка поверх готовой модели.
    init(viewModel: ContactDetailViewModel) {
        _viewModel = State(initialValue: viewModel)
    }

    /// Шапка, звонок, действия.
    var body: some View {
        InlySheetScaffold(title: viewModel.name, closeTitle: L10n.Common.actionClose, onClose: { dismiss() }) {
            VStack(spacing: InlySpacing.s) {
                InlyAvatar(initials: viewModel.initials, size: InlySize.avatarLarge, image: viewModel.avatar)
                if let subtitle = viewModel.subtitle { InlyHintText(text: subtitle, alignment: .center) }
            }
            .frame(maxWidth: .infinity)
            if viewModel.canCall {
                Button(action: viewModel.call) { Label(L10n.Contact.detailCall, sova: InlySymbol.call) }
                    .buttonStyle(.inlyPrimary(.hero))
            }
            if viewModel.canVideoCall {
                Button(action: viewModel.videoCall) { Label(L10n.Communication.chatVideoLabel, sova: InlySymbol.video) }
                    .buttonStyle(.inlySecondary(fullWidth: true))
            }
            if let error = viewModel.errorText { InlyStatusText(text: error, kind: .warning) }
            VStack(spacing: InlySpacing.xxs) {
                InlyActionRow(L10n.Contact.mediaTitle, symbol: InlySymbol.gallery) { viewModel.showsMedia = true }
                // Связанный с книгой контакт показывается под именем из книги — переименовывают там (ADR-043).
                if !viewModel.isSavedToPhone {
                    InlyActionRow(L10n.Contact.detailRename, symbol: InlySymbol.memoryName) { viewModel.showsRename = true }
                }
                if viewModel.isSavedToPhone {
                    InlyActionRow(L10n.Communication.phoneContactsUnlink, symbol: InlySymbol.removeItem) {
                        Task { await viewModel.unlinkPhone() }
                    }
                } else {
                    InlyActionRow(L10n.Communication.phoneContactsSave, symbol: InlySymbol.contacts) { showsPhoneSaveChoice = true }
                }
                InlyActionRow(viewModel.isBlocked ? L10n.Contact.detailUnblock : L10n.Contact.detailBlock, symbol: InlySymbol.block) {
                    if viewModel.isBlocked { Task { await viewModel.toggleBlock() } } else { viewModel.showsBlockConfirmation = true }
                }
                InlyActionRow(L10n.Contact.detailDelete, symbol: InlySymbol.delete, isDestructive: true) { viewModel.showsDeleteConfirmation = true }
            }
            .inlyCard()
        }
        .confirmationDialog(L10n.Contact.detailBlockConfirm, isPresented: $viewModel.showsBlockConfirmation, titleVisibility: .visible) {
            Button(L10n.Contact.detailBlock, role: .destructive) { Task { await viewModel.toggleBlock() } }
            Button(L10n.Common.actionCancel, role: .cancel) {}
        }
        .confirmationDialog(L10n.Contact.detailDelete, isPresented: $viewModel.showsDeleteConfirmation, titleVisibility: .visible) {
            Button(L10n.Common.actionDelete, role: .destructive) { Task { await viewModel.delete() } }
            Button(L10n.Common.actionCancel, role: .cancel) {}
        }
        .confirmationDialog(L10n.Communication.phoneContactsSave, isPresented: $showsPhoneSaveChoice, titleVisibility: .visible) {
            Button(L10n.Communication.phoneContactsNew) { Task { await viewModel.saveToPhone() } }
            Button(L10n.Communication.phoneContactsExisting) { Task { await viewModel.pickPhoneContact() } }
            Button(L10n.Common.actionCancel, role: .cancel) {}
        }
        .sheet(item: $viewModel.callSetup) { target in
            CallSetupSheet(viewModel: CallSetupViewModel(container: container, target: target))
        }
        .sheet(isPresented: $viewModel.showsRename) {
            ContactNameSheet(suggestion: viewModel.label, onSave: viewModel.rename)
        }
        .sheet(isPresented: $viewModel.showsMedia) {
            ContactMediaSheet(viewModel: ContactMediaViewModel(container: container, contactID: viewModel.contactID))
        }
        .sheet(isPresented: $viewModel.showsPhoneContactPicker) {
            PhoneContactPicker { id in
                viewModel.showsPhoneContactPicker = false
                if let id { Task { await viewModel.saveToPhone(existingIdentifier: id) } }
            }
        }
        .contactAccessPicker(isPresented: $viewModel.showsContactAccessPicker) { ids in
            if let id = ids.first { Task { await viewModel.saveToPhone(existingIdentifier: id) } }
        }
        .onChange(of: viewModel.isDeleted) { _, deleted in
            if deleted { dismiss() }
        }
    }
}

#if DEBUG
#Preview("Карточка контакта") {
    // Контейнер превью с демо-контактами.
    let container = AppContainer.preview()
    ContactDetailSheet(viewModel: ContactDetailViewModel(container: container, contactID: CommunicationPreviewData.anna.id))
        .environment(container)
        .onAppear { CommunicationPreviewData.fill(container.communication) }
}
#endif
