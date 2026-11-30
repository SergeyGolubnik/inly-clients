//
//  InviteSheet.swift
//  Inly · Приглашение: лист
//
//  Что делает: лист «Добавить контакт» — сегменты «Мой QR» / «Сканировать», содержимое вкладки, ошибка; листы
//  «Поделиться» и «Как записать?».
//  Зачем: обмен QR в обе стороны в одном листе (план «Общение» §5 сценарий 4).
//  Связи: InviteViewModel, InviteMyQRView, InviteScanView, ContactNameSheet, InlySheetScaffold, InlySegmentedPicker,
//  InlyShareSheet, InlyErrorCard; CommunicationScreen.
//

import SwiftUI

/// Лист «Добавить контакт».
struct InviteSheet: View {
    /// Модель листа.
    @State private var viewModel: InviteViewModel
    /// Закрыть лист.
    @Environment(\.dismiss) private var dismiss

    /// Лист поверх готовой модели.
    init(viewModel: InviteViewModel) {
        _viewModel = State(initialValue: viewModel)
    }

    /// Сегменты, вкладка, ошибка и листы.
    var body: some View {
        InlySheetScaffold(title: L10n.Invite.title, closeTitle: L10n.Common.actionClose, onClose: { dismiss() }) {
            InlySegmentedPicker(title: L10n.Invite.title, selection: $viewModel.tab, label: \.title)
            if let error = viewModel.errorText { InlyStatusText(text: error, kind: .warning) }
            Group {
                switch viewModel.tab {
                case .myQR:
                    InviteMyQRView(viewModel: viewModel)
                case .scan:
                    InviteScanView(viewModel: viewModel)
                }
            }
            // «Мои приглашения» — push внутри стека листа: два листа подряд iOS молча не показывает (ERR-0018).
            .navigationDestination(isPresented: $viewModel.showsInviteList) {
                InviteListView(viewModel: viewModel.inviteList)
            }
        }
        // Форма «Как вас называть?» короткая: без прокрутки — иначе после клавиатуры аватар уезжает под шапку (ERR-0017).
        .scrollDisabled(showsShortNameForm)
        .task { await viewModel.onAppear() }
        .task(id: viewModel.ticket?.code) { await viewModel.watchRedemption() }
        .onDisappear { viewModel.onDisappear() }
        .sheet(isPresented: $viewModel.showsShareSheet) {
            InlyShareSheet(items: viewModel.shareItems, onComplete: viewModel.shared(channel:))
                .presentationDetents([.medium, .large])
        }
        .sheet(item: $viewModel.namePrompt) { prompt in
            ContactNameSheet(suggestion: prompt.suggestion) { name in viewModel.saveName(name, for: prompt.id) }
        }
    }

    /// Лист с короткой формой имени: прокрутка выключена, пока форму не сменили на QR или список (ERR-0017).
    private var showsShortNameForm: Bool {
        viewModel.tab == .myQR && viewModel.asksName && !viewModel.showsInviteList
    }
}

#if DEBUG
#Preview("Добавить контакт") {
    // Контейнер превью.
    let container = AppContainer.preview()
    InviteSheet(viewModel: InviteViewModel(container: container))
}
#endif
