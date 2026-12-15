//
//  ChannelScreen.swift
//  Inly · Каналы (C-0073)
//
//  Что делает: показывает ленту, реакции, ветку и композер автора.
//  Зачем: у канала отдельная лента и права.
//  Связи: ChannelViewModel, ChannelComments, дизайн-система Inly.
//

import PhotosUI
import SwiftUI
import UIKit

/// Экран чтения канала и публикации постов.
struct ChannelScreen: View {
    /// Состояние открытого канала.
    @Environment(AppContainer.self) private var container
    @Environment(\.dismiss) private var dismiss
    @State private var viewModel: ChannelViewModel
    /// «Инфо канала»: подписчики, ссылка, отписка (лист групп с текстами канала).
    @State private var showsInfo = false
    /// Черновик нового поста.
    @State private var draft = ""
    /// Текст правки существующего поста.
    @State private var editDraft = ""
    /// Пост, удаление которого подтверждаем.
    @State private var deletion: ChannelPost?
    /// Выбранное в галерее фото.
    @State private var photoItem: PhotosPickerItem?
    /// Идёт чтение выбранного фото из галереи.
    @State private var isLoadingPhoto = false

    /// Чтение фото или его выбор ещё не завершены: отправка, удаление и новый выбор заблокированы.
    private var photoBusy: Bool { isLoadingPhoto || photoItem != nil }

    /// Экран над моделью канала.
    init(viewModel: ChannelViewModel) {
        _viewModel = State(initialValue: viewModel)
    }

    /// Шапка, состояния ленты, нижняя панель и модальные окна.
    var body: some View {
        let posts = viewModel.posts
        VStack(spacing: 0) {
            if viewModel.waitingKey {
                status(L10n.Channels.waitingKey)
            }
            if let error = viewModel.errorText, !viewModel.waitingKey || error != L10n.Channels.waitingKey {
                status(error)
            }
            feed(posts)
        }
        .safeAreaInset(edge: .bottom, spacing: 0) {
            if viewModel.canPost { composer }
        }
        .background(InlyColor.screenBackground)
        .toolbar(.visible, for: .navigationBar)
        .toolbar(.hidden, for: .tabBar)
        .navigationBarTitleDisplayMode(.inline)
        .navigationTitle(viewModel.title)
        .toolbar {
            ToolbarItem(placement: .principal) {
                Button { showsInfo = true } label: {
                    VStack(spacing: InlySpacing.xxs) {
                        Text(viewModel.title).inlyFont(.headline).lineLimit(1).foregroundStyle(InlyColor.textPrimary)
                        InlyHintText(text: viewModel.subscriberText)
                    }
                    .accessibilityElement(children: .combine)
                }
                .buttonStyle(.plain)
                .accessibilityIdentifier("channel.info")
            }
            if viewModel.canPost {
                ToolbarItem(placement: .topBarTrailing) {
                    Menu {
                        Button(viewModel.comments ? L10n.Channels.commentTurnOff : L10n.Channels.commentTurnOn) {
                            Task { await viewModel.toggleComments() }
                        }
                    } label: {
                        Image(sova: InlySymbol.more)
                            .accessibilityLabel(L10n.Channels.actions)
                    }
                    .disabled(viewModel.isActing)
                }
            }
        }
        .task { await viewModel.load() }
        .sheet(isPresented: $showsInfo) {
            if let model = GroupInfoViewModel(container: container, groupID: viewModel.groupID, onLeft: {
                showsInfo = false
                dismiss()
            }) {
                GroupInfoSheet(viewModel: model)
            }
        }
        .onChange(of: posts.last?.num) { _, _ in
            Task { await viewModel.markLatestRead() }
        }
        .sheet(item: Binding(get: { viewModel.openThread }, set: { if $0 == nil { viewModel.closeComments() } })) { thread in
            ChannelComments(viewModel: viewModel, parentID: thread.id)
        }
        .fullScreenCover(item: Binding(get: { viewModel.viewer }, set: { viewModel.viewer = $0 })) { target in
            AttachmentViewerScreen(target: target) { viewModel.viewer = nil }
        }
        .task(id: photoItem) {
            guard let item = photoItem else { return }
            isLoadingPhoto = true
            defer { isLoadingPhoto = false }
            let data = try? await item.loadTransferable(type: Data.self)
            guard !Task.isCancelled else { return }
            viewModel.setPhoto(data: data)
            photoItem = nil
        }
        .confirmationDialog(L10n.Channels.deleteConfirm, isPresented: showDeletion, titleVisibility: .visible,
                            presenting: deletion) { post in
            Button(L10n.Chat.menuDelete, role: .destructive) {
                Task { await viewModel.delete(post) }
            }
            Button(L10n.Common.actionCancel, role: .cancel) {}
        }
    }

    /// Привязка диалога к кандидату на удаление.
    private var showDeletion: Binding<Bool> {
        Binding(get: { deletion != nil }, set: { if !$0 { deletion = nil } })
    }

    /// Сообщение об ожидании ключа или отказе.
    private func status(_ text: String) -> some View {
        InlyStatusText(text: text, kind: .warning)
            .padding(.horizontal, InlySpacing.screenPadding)
            .padding(.vertical, InlySpacing.s)
            .accessibilityAddTraits(.updatesFrequently)
    }

    /// Посты по порядку публикации, последняя запись внизу.
    private func feed(_ posts: [ChannelPost]) -> some View {
        ScrollView {
            LazyVStack(alignment: .leading, spacing: InlySpacing.s) {
                ForEach(posts) { post in
                    postCard(post)
                }
            }
            .padding(.horizontal, InlySpacing.screenPadding)
            .padding(.vertical, InlySpacing.m)
            .inlyReadableWidth()
        }
        .defaultScrollAnchor(.bottom)
        .overlay {
            if posts.isEmpty, !viewModel.waitingKey {
                InlyHintText(text: L10n.Channels.postEmpty, alignment: .center).allowsHitTesting(false)
            }
        }
        .scrollDismissesKeyboard(.interactively)
        .refreshable { await viewModel.load() }
    }

    /// Карточка со входом в обсуждение.
    private func postCard(_ post: ChannelPost) -> some View {
        VStack(alignment: .leading, spacing: InlySpacing.s) {
            PostContent(post: post, fallbackAuthor: viewModel.authorName(for: post), viewModel: viewModel)
            if !post.deleted {
                if !post.reactions.isEmpty { reactionBar(post) }
                if viewModel.comments {
                    Button {
                        viewModel.openComments(post)
                    } label: {
                        Label(L10n.Channels.commentCount(post.commentCount), sova: InlySymbol.message)
                    }
                    .buttonStyle(.inlySecondary)
                }
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .inlyCard()
        .contextMenu {
            if !post.deleted, !viewModel.isActing { postActions(post) }
        }
    }

    /// Счётчики реакций с отметкой своего выбора.
    private func reactionBar(_ post: ChannelPost) -> some View {
        ScrollView(.horizontal) {
            HStack(spacing: InlySpacing.xs) {
                ForEach(post.reactions.keys.sorted(), id: \.self) { emoji in
                    let title = L10n.Channels.reactionCount(emoji, post.reactions[emoji, default: 0])
                    let isSelected = emoji == post.myReaction
                    Button {
                        Task { await viewModel.react(post, emoji: emoji) }
                    } label: {
                        if isSelected { Label(title, sova: InlySymbol.messageSent) } else { Text(title) }
                    }
                    .buttonStyle(.inlyQuiet)
                    .accessibilityAddTraits(isSelected ? .isSelected : [])
                    .disabled(viewModel.isActing)
                }
            }
        }
        .scrollIndicators(.hidden)
    }

    /// Действия по роли: реакции всем, управление постом авторам.
    @ViewBuilder
    private func postActions(_ post: ChannelPost) -> some View {
        Menu(L10n.Channels.reactionMenu) {
            ForEach(ChannelViewModel.emojis, id: \.self) { emoji in
                Button {
                    Task { await viewModel.react(post, emoji: emoji) }
                } label: {
                    if post.myReaction == emoji {
                        Label(emoji, sova: InlySymbol.messageSent)
                    } else {
                        Text(emoji)
                    }
                }
            }
        }
        if viewModel.canPost {
            if post.mine, !post.locked, !viewModel.waitingKey {
                Button(L10n.Chat.menuEdit) {
                    viewModel.beginEdit(post)
                    editDraft = post.text ?? ""
                }
            }
            Button(post.pinned ? L10n.Chat.listUnpin : L10n.Chat.listPin) {
                Task { await viewModel.pin(post) }
            }
            Button(L10n.Chat.menuDelete, role: .destructive) { deletion = post }
        }
    }

    /// Нижняя панель нового поста или редактирования.
    private var composer: some View {
        let isEditing = viewModel.editingID != nil
        let leading: AnyView? = isEditing || !viewModel.canAttachPhoto ? nil : AnyView(
            PhotosPicker(selection: $photoItem, matching: .images) {
                Image(sova: InlySymbol.attach)
                    .inlyFont(.headline)
                    .foregroundStyle(InlyColor.textSecondary)
                    .frame(minWidth: InlySize.minTapHeight, minHeight: InlySize.minTapHeight)
            }
            .accessibilityLabel(L10n.Channels.photoAttach)
            .disabled(viewModel.isActing || viewModel.waitingKey || photoBusy)
        )
        return VStack(alignment: .leading, spacing: InlySpacing.xs) {
            if isEditing {
                InlyOverlineHeader(L10n.Chat.composerEditing) {
                    Button(L10n.Common.actionCancel) {
                        viewModel.cancelEdit()
                    }
                    .buttonStyle(.inlyQuiet)
                    .disabled(viewModel.isActing)
                }
                .padding(.horizontal, InlySpacing.screenPadding)
            } else if let preview = viewModel.photoPreview {
                HStack(spacing: InlySpacing.s) {
                    Image(uiImage: preview)
                        .resizable()
                        .scaledToFill()
                        .frame(width: 64, height: 64)
                        .clipped()
                        .clipShape(RoundedRectangle(cornerRadius: InlyRadius.card))
                        .accessibilityLabel(L10n.Channels.photoTitle)
                    InlyIconButton(symbol: InlySymbol.close, accessibilityLabel: L10n.Common.actionClose,
                                   style: .muted, action: viewModel.removePhoto)
                        .disabled(viewModel.isActing || photoBusy)
                    Spacer()
                }
                .padding(.horizontal, InlySpacing.screenPadding)
                .inlyReadableWidth()
            }
            Composer(draft: isEditing ? $editDraft : $draft, prompt: L10n.Channels.postPrompt,
                            actionTitle: isEditing ? L10n.Groups.actionSave : L10n.Chat.composerSend,
                            disabled: viewModel.isActing || viewModel.waitingKey || photoBusy, leading: leading,
                            isBusy: viewModel.isUploadingPhoto || photoBusy,
                            hasAttachment: !isEditing && viewModel.photoPreview != nil) {
                let text = isEditing ? editDraft : draft
                Task {
                    guard !photoBusy else { return }
                    if await viewModel.send(text), !isEditing, draft == text { draft = "" }
                }
            }
        }
        .background(InlyColor.screenBackground)
    }
}

/// Общие части ленты и ветки комментариев.
extension ChannelScreen {
    /// Содержимое одного поста или комментария, без действий.
    struct PostContent: View {
        /// Расшифрованная строка ленты или заглушка ядра.
        let post: ChannelPost
        /// Подпись автора, если имени в содержимом нет: название канала для поста, «Автор» для комментария.
        var fallbackAuthor: String = L10n.Channels.postAuthor
        /// Готовая подпись (комментарий: метка контакта, C-0074); nil — имя из содержимого или `fallbackAuthor`.
        var author: String?
        /// Модель канала для фото ленты; nil — без загрузки фото (превью).
        var viewModel: ChannelViewModel?

        /// Максимальная сторона фото в посте.
        static let photoMaxSide: CGFloat = 320

        /// Размер фото по пропорции с ограничением максимальной стороны: рамка совпадает с картинкой, скругление видно.
        static func photoDisplaySize(_ size: CGSize) -> CGSize {
            guard size.width > 0, size.height > 0 else { return CGSize(width: photoMaxSide, height: photoMaxSide) }
            let scale = min(1, photoMaxSide / max(size.width, size.height))
            return CGSize(width: max(1, (size.width * scale).rounded()), height: max(1, (size.height * scale).rounded()))
        }

        /// Автор, время, содержимое и метки состояния.
        var body: some View {
            VStack(alignment: .leading, spacing: InlySpacing.xs) {
                HStack {
                    Text(author ?? post.authorName ?? fallbackAuthor).inlyFont(.subheadlineEmphasized)
                    Spacer()
                    Text(post.createdAt.shortStamp()).inlyFont(.caption)
                }
                .foregroundStyle(InlyColor.textSecondary)
                if post.deleted {
                    InlyHintText(text: L10n.Channels.postDeleted)
                } else if post.locked {
                    InlyHintText(text: L10n.Channels.postLocked)
                } else {
                    let showsPhoto = viewModel != nil && post.attachment?.mime.hasPrefix("image/") == true
                    if showsPhoto, let attachment = post.attachment {
                        attachmentView(attachment)
                    }
                    if let text = post.text {
                        Text(text).inlyFont(.body).foregroundStyle(InlyColor.textPrimary)
                            .frame(maxWidth: .infinity, alignment: .leading)
                    }
                    if !showsPhoto, let attachment = post.attachment {
                        attachmentView(attachment)
                    }
                }
                if !post.deleted {
                    ViewThatFits(in: .horizontal) {
                        HStack(spacing: InlySpacing.s) { metadata }
                        VStack(alignment: .leading, spacing: InlySpacing.xxs) { metadata }
                    }
                    .inlyFont(.caption)
                    .foregroundStyle(InlyColor.textSecondary)
                }
            }
        }

        /// Фото поста с загрузкой и заглушкой; не картинка — имя файла, как раньше.
        @ViewBuilder
        private func attachmentView(_ attachment: ChannelAttachment) -> some View {
            if attachment.mime.hasPrefix("image/"), let viewModel {
                if let image = viewModel.mediaImage(for: attachment) {
                    let size = Self.photoDisplaySize(image.size)
                    Button {
                        viewModel.openPhoto(attachment)
                    } label: {
                        Image(uiImage: image)
                            .resizable()
                            .scaledToFill()
                            .frame(width: size.width, height: size.height)
                            .clipped()
                            .clipShape(RoundedRectangle(cornerRadius: InlyRadius.card))
                    }
                    .buttonStyle(.plain)
                    .accessibilityLabel(L10n.Channels.photoTitle)
                } else {
                    ZStack {
                        RoundedRectangle(cornerRadius: InlyRadius.card).fill(InlyColor.surfaceCard)
                        if viewModel.mediaFailed(for: attachment) {
                            InlyHintText(text: L10n.Channels.photoError, alignment: .center)
                                .padding(InlySpacing.s)
                        } else {
                            ProgressView()
                        }
                    }
                    .frame(width: 220, height: 150)
                    .task(id: attachment.id) {
                        await viewModel.loadMedia(attachment)
                    }
                }
            } else {
                InlyHintText(text: attachment.name ?? L10n.Channels.postAttachment)
            }
        }

        /// Закреп, отметка правки и просмотры поста.
        @ViewBuilder
        private var metadata: some View {
            if post.pinned { Label(L10n.Channels.postPinned, sova: InlySymbol.pin) }
            if post.editedAt != nil { Text(L10n.Channels.postEdited) }
            if post.parentID == nil { Label(L10n.Channels.postViews(post.views), sova: InlySymbol.lastSeen) }
        }
    }

    /// Общий текстовый композер канала и ветки.
    struct Composer: View {
        /// Текст, сохраняемый при ошибке.
        @Binding var draft: String
        /// Подсказка в пустом поле.
        let prompt: String
        /// Название кнопки отправки или сохранения.
        let actionTitle: String
        /// Ввод недоступен без ключа или во время отправки.
        let disabled: Bool
        /// Кнопка-скрепка слева от поля; nil — без вложения.
        var leading: AnyView? = nil
        /// Индикатор загрузки фото.
        var isBusy = false
        /// Есть фото: разрешаем отправку без текста.
        var hasAttachment = false
        /// Намерение отправить текущий текст.
        let submit: () -> Void

        /// Многострочное поле с кнопкой отправки.
        var body: some View {
            HStack(alignment: .bottom, spacing: InlySpacing.s) {
                if let leading { leading }
                TextField(prompt, text: $draft, axis: .vertical)
                    .inlyFont(.body)
                    .lineLimit(1...4)
                    .inlyCard(.compact)
                    .disabled(disabled)
                if isBusy { ProgressView() }
                Button(actionTitle, action: submit)
                    .buttonStyle(.inlySecondary)
                    .disabled(disabled || (draft.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty && !hasAttachment))
            }
            .padding(.horizontal, InlySpacing.screenPadding)
            .padding(.vertical, InlySpacing.s)
            .inlyReadableWidth()
            .background(InlyColor.screenBackground)
        }
    }
}

#if DEBUG
#Preview("Канал") {
    NavigationStack { ChannelScreen(viewModel: .preview()) }
}

#Preview("Карточка и композер") {
    let post = ChannelPost(id: "preview", num: 1, seq: 1, authorMemberID: "me", parentID: nil, ep: 1,
                           createdAt: Date(), editedAt: nil, deleted: false, pinned: true, commentCount: 0, views: 6,
                           reactions: [:], myReaction: nil, text: "See you in the courtyard on Saturday.", attachment: nil,
                           sticker: nil, linkPreview: nil, authorName: "Anna", replyTo: nil, locked: false, mine: true)
    VStack {
        ChannelScreen.PostContent(post: post).inlyCard()
        ChannelScreen.Composer(draft: .constant(""), prompt: L10n.Channels.postPrompt,
                               actionTitle: L10n.Chat.composerSend, disabled: false, submit: {})
    }
    .inlyPreviewCanvas()
}
#endif
