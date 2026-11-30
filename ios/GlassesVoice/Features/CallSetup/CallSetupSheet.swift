//
//  CallSetupSheet.swift
//  Inly · Набор звонка: лист
//
//  Что делает: лист «Звонок по ссылке» / «Звонок: <имя>» — «Как вас называть?» (если имени нет), галочка «имя
//  в превью» и главная кнопка.
//  Зачем: второе касание из трёх до звонка (план «Общение» §5 сценарий 2); экран звонка открывается сам, лист закрывается.
//  Связи: CallSetupViewModel, InlySheetScaffold, InlyTextField, CommunicationScreen,
//  AccessibilityID.callSetupPrimary.
//

import SwiftUI

/// Лист набора звонка.
struct CallSetupSheet: View {
    /// Модель листа.
    @State private var viewModel: CallSetupViewModel
    /// Закрыть лист.
    @Environment(\.dismiss) private var dismiss

    /// Лист поверх готовой модели.
    init(viewModel: CallSetupViewModel) {
        _viewModel = State(initialValue: viewModel)
    }

    /// Поля листа и главная кнопка.
    var body: some View {
        InlySheetScaffold(title: viewModel.title, closeTitle: L10n.Common.actionCancel, onClose: { dismiss() }) {
            if viewModel.asksName {
                InlyTextField(title: L10n.Invite.nameTitle, text: $viewModel.displayName, prompt: L10n.Invite.namePrompt,
                              footnote: L10n.Invite.nameFootnote)
            }
            if viewModel.isLink {
                Toggle(L10n.Call.setupPreviewName, isOn: $viewModel.showsNameInPreview)
                    .inlyFont(.subheadline)
                    .tint(InlyColor.accent)
            }
            Button(viewModel.primaryTitle) { Task { await viewModel.start() } }
                .buttonStyle(.inlyPrimary(.hero))
                .accessibilityIdentifier(AccessibilityID.callSetupPrimary)
        }
        .onChange(of: viewModel.didStart) { _, started in
            if started { dismiss() }
        }
    }
}

#if DEBUG
#Preview("Набор по ссылке") {
    // Контейнер превью.
    let container = AppContainer.preview()
    CallSetupSheet(viewModel: CallSetupViewModel(container: container, target: .link))
}

#Preview("Набор контакту") {
    // Контейнер превью.
    let container = AppContainer.preview()
    CallSetupSheet(viewModel: CallSetupViewModel(container: container, target: .contact(id: CommunicationPreviewData.anna.id,
                                                                                         name: String("Anna"))))
}
#endif
