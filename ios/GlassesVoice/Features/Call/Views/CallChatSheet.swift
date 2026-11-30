//
//  CallChatSheet.swift
//  Inly · Звонок · Подвью
//
//  Что делает: лист «Чат» поверх идущего звонка с гостем по ссылке: реплики пузырями (у гостя — перевод и оригинал),
//  композер; чат недоступен — подпись.
//  Зачем: 2.0-B, Ф9 (вопрос 11a, «да» владельца 12.10): собеседник без приложения пишет со страницы `/c/<код>`, звонящий
//  отвечает отсюда; звук звонка при этом продолжается.
//  Связи: CallChatViewModel, InlyMessageBubble, InlyComposer, InlySheetScaffold, CallScreen.
//

import SwiftUI

/// Лист чата с гостем.
struct CallChatSheet: View {
    /// Модель листа.
    @State private var viewModel: CallChatViewModel
    /// Закрыть.
    @Environment(\.dismiss) private var dismiss

    /// Лист над моделью.
    init(viewModel: CallChatViewModel) {
        _viewModel = State(initialValue: viewModel)
    }

    /// Реплики и поле.
    var body: some View {
        NavigationStack {
            ScrollView {
                LazyVStack(spacing: InlySpacing.s) {
                    if viewModel.rows.isEmpty {
                        InlyHintText(text: viewModel.emptyText, alignment: .center).padding(.top, InlySpacing.xl)
                    }
                    ForEach(viewModel.rows) { row in
                        InlyMessageBubble(text: row.text, meta: row.meta, statusSymbol: row.statusSymbol,
                                          footnote: row.footnote, footnoteIsError: row.footnoteIsError, isMine: row.isMine)
                    }
                }
                .padding(.vertical, InlySpacing.m)
            }
            .contentMargins(.horizontal, InlySpacing.chatSideInset, for: .scrollContent)
            .defaultScrollAnchor(.bottom)
            .defaultScrollAnchor(.bottom, for: .sizeChanges)
            .background(InlyColor.screenBackground)
            .safeAreaInset(edge: .bottom) {
                if let note = viewModel.unavailableText {
                    InlyHintText(text: note, alignment: .center).padding(InlySpacing.screenPadding)
                } else {
                    InlyComposer(text: $viewModel.text, prompt: L10n.Chat.composerPlaceholder, sendLabel: L10n.Chat.composerSend,
                                 canSend: viewModel.canSend, onSend: viewModel.send)
                }
            }
            .navigationTitle(L10n.Call.chatTitle)
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .confirmationAction) { Button(L10n.Common.actionClose) { dismiss() } }
            }
        }
        .presentationDetents([.medium, .large])
        .onAppear { viewModel.setOpen(true) }
        .onDisappear { viewModel.setOpen(false) }
    }
}

#if DEBUG
#Preview("Чат с гостем") {
    // Контейнер превью (звонка нет — подпись «звонок завершён»).
    let container = AppContainer.preview()
    CallChatSheet(viewModel: CallChatViewModel(calls: container.calls))
}
#endif
