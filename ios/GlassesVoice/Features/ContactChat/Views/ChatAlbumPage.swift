//
//  ChatAlbumPage.swift
//  Inly · Экран контакта · Подвью
//
//  Что делает: показывает фото одного альбома, добавляет фото из чата и убирает лишние.
//  Зачем: выбор — касанием плиток, чтобы собрать альбом мог любой член семьи.
//  Связи: ChatAlbumsSheet, ContactChatViewModel+Albums, AttachmentViewerScreen (C-0116).
//

import SwiftUI

/// Один альбом.
struct ChatAlbumPage<Status: View>: View {
    /// Что делает касание плитки.
    private enum Mode {
        /// Открыть, отметить для добавления, отметить для изъятия.
        case view, add, drop
    }

    /// Модель чата.
    let model: ContactChatViewModel
    /// Альбом с текущим составом.
    let album: Album
    /// Очередь отправки и новые участники.
    @ViewBuilder let status: () -> Status
    /// Вернуться к списку.
    let onBack: () -> Void
    /// Режим касания.
    @State private var mode = Mode.view
    /// Отмеченные фото.
    @State private var chosen: Set<String> = []
    /// Новое название; nil — окно ввода закрыто.
    @State private var newName: String?
    /// Фото на весь экран.
    @State private var viewer: AttachmentViewerTarget?

    /// Сетка и действия текущего режима.
    var body: some View {
        let tiles = mode == .add ? model.photos(for: album) : album.photos
        InlySheetScaffold(title: album.name, spacing: InlySpacing.l,
                          closeTitle: mode == .view ? L10n.Chat.albumsBack : L10n.Common.actionCancel,
                          onClose: { if mode == .view { onBack() } else { finish() } }) {
            if tiles.isEmpty {
                InlyHintText(text: mode == .add ? L10n.Chat.albumsNoPhotos : L10n.Chat.albumsPhotosEmpty)
                    .padding(.horizontal, InlySpacing.listRowHorizontal)
            }
            LazyVGrid(columns: [GridItem(.adaptive(minimum: InlySize.avatarLarge), spacing: InlySpacing.xs)], spacing: InlySpacing.xs) {
                ForEach(Array(tiles.enumerated()), id: \.element.id) { index, photo in tile(photo, index + 1) }
            }
        } bottomBar: {
            VStack(spacing: InlySpacing.s) { actions(tiles) }.albumBottomBar()
        }
        .albumNameAlert(L10n.Chat.albumsName, name: $newName) { name in
            if let change = album.rename(name) { Task { await model.changeAlbums([change]) } }
        }
        .fullScreenCover(item: $viewer) { target in
            AttachmentViewerScreen(target: target) { viewer = nil }
        }
    }

    /// Обычные действия или подтверждение выбора.
    @ViewBuilder
    private func actions(_ tiles: [AlbumPhoto]) -> some View {
        if mode == .view {
            status()
            ViewThatFits(in: .horizontal) {
                HStack(spacing: InlySpacing.l) { tools }
                VStack(spacing: InlySpacing.xs) { tools }
            }
            Button(L10n.Chat.albumsAdd) { mode = .add }
                .buttonStyle(.inlyPrimary(.wide))
                .accessibilityIdentifier(AccessibilityID.albumsAdd)
        } else {
            // Отмеченное фото могли убрать на другом устройстве.
            let ready = tiles.map(\.id).filter(chosen.contains)
            InlyHintText(text: mode == .add ? L10n.Chat.albumsAddHint : L10n.Chat.albumsDropHint)
            Button(mode == .add ? L10n.Chat.albumsAddCount(ready.count) : L10n.Chat.albumsDropCount(ready.count)) {
                let changes = mode == .add ? album.add(ready) : album.drop(ready)
                finish()
                Task { await model.changeAlbums(changes) }
            }
            .buttonStyle(.inlyPrimary(.wide))
            .disabled(ready.isEmpty)
            .accessibilityIdentifier(AccessibilityID.albumsConfirm)
        }
    }

    /// Название и изъятие.
    @ViewBuilder
    private var tools: some View {
        tool(L10n.Chat.albumsRename) { newName = album.name }
        if !album.photos.isEmpty {
            tool(L10n.Chat.albumsDrop) { mode = .drop }
        }
    }

    /// Тихая кнопка с областью касания полной высоты.
    private func tool(_ title: String, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            Text(title)
                .frame(minHeight: InlySize.minTapHeight)
                .contentShape(Rectangle())
        }
        .buttonStyle(.inlyQuiet)
    }

    /// Плитка: фото, загрузка или пустое место, в режиме выбора — с отметкой.
    private func tile(_ photo: AlbumPhoto, _ number: Int) -> some View {
        let isChosen = mode != .view && chosen.contains(photo.id)
        return Button { tap(photo) } label: {
            InlyColor.surfaceCard
                .aspectRatio(1, contentMode: .fit)
                .overlay { picture(photo) }
                .clipShape(RoundedRectangle(cornerRadius: InlyRadius.capture))
                .overlay(alignment: .topTrailing) {
                    if isChosen {
                        Image(sova: InlySymbol.checkmark)
                            .inlyFont(.footnote)
                            .foregroundStyle(InlyColor.onAccent)
                            .padding(InlySpacing.xs)
                            .background(InlyColor.accent, in: Circle())
                            .padding(InlySpacing.xs)
                    }
                }
                .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .accessibilityLabel(label(photo, number))
        .accessibilityAddTraits(isChosen ? .isSelected : [])
    }

    /// Миниатюра или причина, почему её нет.
    @ViewBuilder
    private func picture(_ photo: AlbumPhoto) -> some View {
        if let image = model.thumbnail(of: photo) {
            Image(uiImage: image).resizable().scaledToFill()
        } else if photo.source?.attachment?.transfer == .downloading {
            ProgressView()
        } else {
            Image(sova: photo.canDownload ? InlySymbol.download : InlySymbol.gallery)
                .inlyFont(.headline)
                .foregroundStyle(InlyColor.textSecondary)
        }
    }

    /// Подпись плитки для VoiceOver.
    private func label(_ photo: AlbumPhoto, _ number: Int) -> String {
        if photo.localFile != nil { return L10n.Chat.albumsPhoto(number) }
        return photo.canDownload ? L10n.Chat.albumsPhotoDownload(number) : L10n.Chat.albumsPhotoMissing(number)
    }

    /// Открыть, скачать или отметить.
    private func tap(_ photo: AlbumPhoto) {
        if mode == .view {
            Task { viewer = await model.openAlbumPhoto(photo) }
        } else if chosen.remove(photo.id) == nil {
            chosen.insert(photo.id)
        }
    }

    /// Выбор закончен или отменён.
    private func finish() {
        mode = .view
        chosen = []
    }
}

#if DEBUG
#Preview("Альбом") {
    ChatAlbumPage(model: ContactChatViewModel(container: .preview(), contactID: CommunicationPreviewData.anna.id),
                  album: Album(id: String("a"), name: String("Lake"), photos: [], rev: 1), status: { EmptyView() }, onBack: {})
}
#endif
