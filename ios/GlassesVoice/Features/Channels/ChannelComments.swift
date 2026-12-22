//
//  ChannelComments.swift
//  Inly · Каналы (C-0073)
//
//  Что делает: показывает ветку и поле ввода.
//  Зачем: обсуждение не смешивается с лентой канала.
//  Связи: ChannelViewModel, ChannelScreen, InlySheetScaffold.
//

import SwiftUI

/// Лист комментариев к одному посту.
struct ChannelComments: View {
    /// Общая модель с экраном ленты.
    let viewModel: ChannelViewModel
    /// Родительский пост открытой ветки.
    let parentID: String
    /// Черновик комментария.
    @State private var draft = ""
    /// Действие закрытия листа.
    @Environment(\.dismiss) private var dismiss

    /// Список комментариев и композер, пока комментарии разрешены.
    var body: some View {
        let replies = viewModel.replies(to: parentID)
        ScrollViewReader { reader in
            InlySheetScaffold(title: L10n.Channels.commentTitle, spacing: InlySpacing.m,
                              closeTitle: L10n.Common.actionClose, onClose: { dismiss() }) {
                InlyOverlineHeader(L10n.Channels.commentCount(replies.count))
                if replies.isEmpty { InlyHintText(text: L10n.Channels.commentEmpty) }
                LazyVStack(alignment: .leading, spacing: InlySpacing.s) {
                    ForEach(replies) { reply in
                        ChannelScreen.PostContent(post: reply, author: viewModel.commentAuthor(for: reply))
                            .frame(maxWidth: .infinity, alignment: .leading)
                            .inlyCard()
                            .id(reply.id)
                    }
                }
            } bottomBar: {
                VStack(alignment: .leading, spacing: InlySpacing.xs) {
                    if let status = statusText {
                        InlyStatusText(text: status, kind: .warning)
                            .padding(.horizontal, InlySpacing.screenPadding)
                    }
                    if viewModel.comments, !viewModel.isReadOnlyThread(parentID) {
                        ChannelScreen.Composer(draft: $draft, prompt: L10n.Channels.commentPrompt, actionTitle: L10n.Chat.composerSend,
                                        disabled: viewModel.waitingKey || viewModel.isActing) {
                            let text = draft
                            Task {
                                if await viewModel.sendComment(text, parentID: parentID), draft == text { draft = "" }
                            }
                        }
                    }
                }
                .background(InlyColor.screenBackground)
            }
            .onChange(of: replies.last?.id) { _, lastID in
                if let lastID, replies.last?.mine == true { reader.scrollTo(lastID, anchor: .bottom) }
            }
        }
    }

    /// Отказ отправки или причина недоступности поля.
    private var statusText: String? {
        if !viewModel.comments { return L10n.Channels.errorCommentsOff }
        if viewModel.isReadOnlyThread(parentID) { return L10n.Channels.postDeleted }
        if let error = viewModel.commentError { return error }
        return viewModel.waitingKey ? L10n.Channels.waitingKey : nil
    }
}

#if DEBUG
#Preview("Комментарии канала") {
    ChannelComments(viewModel: .preview(), parentID: "preview-post")
}
#endif
