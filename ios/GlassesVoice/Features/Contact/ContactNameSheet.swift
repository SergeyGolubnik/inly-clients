//
//  ContactNameSheet.swift
//  Inly · Контакт: «Как записать?»
//
//  Что делает: лист имени контакта — поле с предложенным именем (имя пригласившего) и подписью «Имя видите только вы»,
//  «Сохранить».
//  Зачем: метка контакта живёт только на устройстве (план §3 «Идентичность и контакты», §5 сценарий 4); тот же лист —
//  «Переименовать» в карточке контакта.
//  Связи: ContactNameViewModel, InlyTextField, InlySheetScaffold; InviteSheet, ContactDetailSheet, IncomingLinkSheet.
//

import SwiftUI

/// Лист «Как записать?».
struct ContactNameSheet: View {
    /// Модель листа.
    @State private var viewModel: ContactNameViewModel
    /// Закрыть лист.
    @Environment(\.dismiss) private var dismiss

    /// Лист с предложенным именем и сохранением.
    init(suggestion: String, onSave: @escaping (String) -> Void) {
        _viewModel = State(initialValue: ContactNameViewModel(suggestion: suggestion, save: onSave))
    }

    /// Поле и «Сохранить».
    var body: some View {
        InlySheetScaffold(title: L10n.Contact.added, closeTitle: L10n.Common.actionClose, onClose: { dismiss() }) {
            InlyTextField(title: L10n.Contact.nameTitle, text: $viewModel.name, prompt: L10n.Communication.contactUnnamed,
                          footnote: L10n.Contact.nameFootnote) {
                viewModel.save()
                dismiss()
            }
            Button(L10n.Contact.nameSave) {
                viewModel.save()
                dismiss()
            }
            .buttonStyle(.inlyPrimary(.wide))
        }
        // Форма короткая: без прокрутки — иначе при фокусе iOS прокручивала поле под шапку листа (ERR-0017).
        .scrollDisabled(true)
        .presentationDetents([.medium])
    }
}

#if DEBUG
#Preview("Как записать?") {
    ContactNameSheet(suggestion: String("Anya")) { _ in }
}
#endif
