//
//  BlockedContactsScreen.swift
//  Inly · Контакт: «Заблокированные»
//
//  Что делает: страница Настройки → «Общение» → «Заблокированные»: контакты и гости по ссылке с кнопкой
//  «Разблокировать»; пусто — «Никто не заблокирован».
//  Зачем: план «Общение» §5 сценарий 8; блок живёт на сервере и переживает переустановку.
//  Связи: BlockedContactsViewModel, InlyContactRow, SettingsCommunicationSection (переход).
//

import SwiftUI

/// «Заблокированные».
struct BlockedContactsScreen: View {
    /// Модель страницы.
    @State private var viewModel: BlockedContactsViewModel

    /// Страница поверх готовой модели.
    init(viewModel: BlockedContactsViewModel) {
        _viewModel = State(initialValue: viewModel)
    }

    /// Список блоков.
    var body: some View {
        Form {
            if let error = viewModel.errorText {
                Section { InlyStatusText(text: error, kind: .warning) }
            }
            if viewModel.isEmpty {
                Section { Text(L10n.Contact.blockedEmpty).foregroundStyle(InlyColor.textSecondary) }
            }
            Section {
                ForEach(viewModel.rows) { row in
                    HStack(spacing: InlySpacing.s) {
                        InlyContactRow(title: row.title, subtitle: row.subtitle, initials: row.initials, tone: .warning,
                                       showsChevron: false) {}
                        Button(L10n.Contact.detailUnblock) { Task { await viewModel.unblock(row.id) } }
                            .buttonStyle(.inlyQuiet)
                    }
                }
            }
        }
        .inlyFormBackdrop()
        .navigationTitle(L10n.Contact.blockedTitle)
        .task { await viewModel.load() }
        .refreshable { await viewModel.load() }
    }
}

#if DEBUG
#Preview("Заблокированные") {
    // Контейнер превью с гостем в блоке.
    let container = AppContainer.preview()
    NavigationStack {
        BlockedContactsScreen(viewModel: BlockedContactsViewModel(container: container))
    }
    .onAppear { CommunicationPreviewData.fill(container.communication) }
    .preferredColorScheme(.dark)
}
#endif
