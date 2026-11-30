//
//  IncomingLinkSheet.swift
//  Inly · Ссылка снаружи: лист
//
//  Что делает: лист по ссылке `/c/<код>` — «Проверяем ссылку…», затем звонок («<Имя> звонит вам через Сову», с переводом
//  или без, карточка «звук транзитом, без записи», «Ответить» / «Отклонить») или приглашение («Добавить в контакты»),
//  либо текст ошибки; после погашения — «Как записать?».
//  Зачем: план «Общение» §5 сценарии 4 и 5а — ссылка на iPhone с Совой открывает приложение, а не браузер.
//  Связи: IncomingLinkViewModel, InlySheetScaffold, InlyAvatar, InlyHintText, ContactNameSheet; CommunicationScreen.
//

import SwiftUI

/// Лист ссылки, открытой снаружи.
struct IncomingLinkSheet: View {
    /// Модель листа.
    @State private var viewModel: IncomingLinkViewModel
    /// Закрыть лист.
    @Environment(\.dismiss) private var dismiss

    /// Лист поверх готовой модели.
    init(viewModel: IncomingLinkViewModel) {
        _viewModel = State(initialValue: viewModel)
    }

    /// Шапка и действия по виду ссылки.
    var body: some View {
        InlySheetScaffold(title: L10n.Communication.tabTitle, closeTitle: L10n.Common.actionClose, onClose: { dismiss() }) {
            VStack(spacing: InlySpacing.l) {
                InlyAvatar(initials: "", size: InlySize.avatarLarge)
                Text(viewModel.title)
                    .inlyFont(.screenTitle)
                    .multilineTextAlignment(.center)

            }
            .frame(maxWidth: .infinity)
            content
        }
        .task { await viewModel.load() }
        .onChange(of: viewModel.stage) { _, stage in
            if stage == .done { dismiss() }
        }
        .sheet(item: $viewModel.namePrompt) { prompt in
            ContactNameSheet(suggestion: prompt.suggestion) { name in viewModel.saveName(name, for: prompt.id) }
        }
    }

    /// Действия по стадии.
    @ViewBuilder
    private var content: some View {
        switch viewModel.stage {
        case .loading, .done:
            ProgressView().frame(maxWidth: .infinity)
        case .call:
            Button(L10n.Incoming.callAnswer) { Task { await viewModel.answer() } }
                .buttonStyle(.inlyPrimary(.hero))
                .disabled(viewModel.isBusy)
            Button(L10n.Incoming.callDecline) { Task { await viewModel.decline() } }
                .buttonStyle(.inlySecondary(fullWidth: true))
        case .contact:
            Button(L10n.Incoming.contactAdd) { Task { await viewModel.addContact() } }
                .buttonStyle(.inlyPrimary(.hero))
                .disabled(viewModel.isBusy)
            InlyHintText(text: L10n.Invite.tiedToPhone)
        case .failed(let message):
            InlyStatusText(text: message, kind: .warning)
        }
    }
}

#if DEBUG
#Preview("Ссылка: проверяем") {
    // Контейнер превью (сервера нет — лист покажет ошибку после загрузки).
    let container = AppContainer.preview()
    IncomingLinkSheet(viewModel: IncomingLinkViewModel(container: container, code: String("7K2M9QXA")))
}
#endif
