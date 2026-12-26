//
//  ChatStickerSheet.swift
//  Inly · Экран контакта · Подвью
//
//  Что делает: лист выбора стикера (C-0072): сверху ряд вкладок — «Недавние» (часы кита; пустые — вкладки нет) и по
//  одной на каждый набор (обложка 32 pt), ниже сетка 4 в ряд; касание отправляет стикер и закрывает лист.
//  Зачем: стикер выбирается в два касания, наборы живут на телефоне и не ходят по сети с сообщением (ADR-079 п.5).
//  Связи: ContactChatScreen (кнопка-смайлик композера), ContactChatViewModel+Stickers.sendSticker, StickerStore,
//  StickerImage; аналог на Android — ChatStickerSheet.kt.
//

import PhotosUI
import SwiftUI

/// Лист выбора стикера.
struct ChatStickerSheet: View {
    /// Наборы и недавние на устройстве.
    @ObservedObject var store: StickerStore
    /// Выбран стикер: он уходит в чат, лист закрывается моделью экрана.
    let onSend: (ChatSticker) -> Void

    /// Вкладка листа: недавние или набор.
    private enum Tab: Hashable {
        /// Недавно отправленные.
        case recent
        /// «Мои стикеры» (C-0126).
        case own
        /// Набор по id.
        case pack(String)
    }

    /// Открытая вкладка.
    @State private var tab: Tab = .recent

    /// Выбор фото для нового стикера.
    @State private var item: PhotosPickerItem?
    /// Фото в редакторе.
    @State private var draft: Draft?
    /// Стикер, который просят удалить.
    @State private var removing: ChatSticker?
    /// Отказ: фото не прочиталось или стикер не сохранён.
    @State private var failed = false

    /// Фото нового стикера.
    private struct Draft: Identifiable {
        /// Новый id на каждый выбор.
        let id = UUID()
        /// Фото.
        let photo: UIImage
    }

    /// Сторона стикера в сетке (pt).
    private static let cellSide: CGFloat = 76
    /// Сторона обложки вкладки (pt).
    private static let coverSide: CGFloat = 32

    /// Вкладки над сеткой, сетка стикеров под ними.
    var body: some View {
        VStack(spacing: InlySpacing.s) {
            tabs
            ScrollView {
                if tab == .own, store.own.isEmpty {
                    InlyHintText(text: L10n.Chat.stickerOwnEmpty, alignment: .center)
                        .padding(InlySpacing.m)
                }
                grid
                    .padding(.horizontal, InlySpacing.screenPadding)
                    .padding(.bottom, InlySpacing.l)
            }
            .scrollIndicators(.hidden)
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .top)
        .background(InlyColor.screenBackground)
        .presentationDetents([.medium, .large])
        .presentationDragIndicator(.visible)
        .onAppear { pickDefaultTab() }
        .onChange(of: item) { Task { await open() } }
        .sheet(item: $draft) { draft in
            StickerEditorView(photo: draft.photo, onSave: { image, emoji in
                failed = store.addOwn(image, emoji: emoji) == nil
                self.draft = nil
            }, onCancel: { self.draft = nil })
        }
        .alert(L10n.Chat.stickerOwnFailed, isPresented: $failed) {}
        .confirmationDialog(L10n.Chat.stickerOwnRemove, isPresented: removeShown, titleVisibility: .visible, presenting: removing) { sticker in
            Button(L10n.Chat.menuDelete, role: .destructive) { store.removeOwn(sticker.id) }
            Button(L10n.Common.actionCancel, role: .cancel) {}
        } message: { _ in
            Text(L10n.Chat.stickerOwnRemoveText)
        }
    }

    /// Вопрос об удалении открыт.
    private var removeShown: Binding<Bool> { Binding { removing != nil } set: { if !$0 { removing = nil } } }

    /// Выбранное фото — в редактор, уменьшенным до 1600 px; не прочиталось — уведомление.
    private func open() async {
        guard let item else { return }
        self.item = nil
        let data = try? await item.loadTransferable(type: Data.self)
        let photo = await Task.detached { data.flatMap { Self.photo($0) } }.value
        if let photo { draft = Draft(photo: photo) } else { failed = true }
    }

    /// Фото из байтов: с учётом поворота камеры, большая сторона не больше 1600 px.
    nonisolated private static func photo(_ data: Data) -> UIImage? {
        let options: [CFString: Any] = [kCGImageSourceCreateThumbnailFromImageAlways: true, kCGImageSourceThumbnailMaxPixelSize: 1600,
                                        kCGImageSourceCreateThumbnailWithTransform: true]
        guard let source = CGImageSourceCreateWithData(data as CFData, nil),
              let image = CGImageSourceCreateThumbnailAtIndex(source, 0, options as CFDictionary) else { return nil }
        return UIImage(cgImage: image)
    }

    /// Ряд вкладок: обложки наборов и часы «Недавних».
    private var tabs: some View {
        ScrollView(.horizontal) {
            HStack(spacing: InlySpacing.xs) {
                if !store.recent.isEmpty {
                    tabButton(.recent, title: L10n.Chat.stickerRecent, symbol: InlySymbol.retention)
                }
                tabButton(.own, title: L10n.Chat.stickerOwnTitle, symbol: InlySymbol.person)
                ForEach(store.packs) { pack in
                    tabButton(.pack(pack.id), title: pack.title(language), cover: pack.cover)
                }
            }
            .padding(.horizontal, InlySpacing.screenPadding)
            .padding(.vertical, InlySpacing.xs)
        }
        .scrollIndicators(.hidden)
    }

    /// Вкладка: обложка набора 32 pt или часы кита; выбранная — с подложкой и обводкой акцентом.
    private func tabButton(_ value: Tab, title: String, cover: ChatSticker? = nil, symbol: String = InlySymbol.retention) -> some View {
        let selected = tab == value
        return Button { tab = value } label: {
            Group {
                if let cover {
                    StickerImage(sticker: cover, store: store, side: Self.coverSide)
                } else {
                    Image(sova: symbol)
                        .inlyFont(.subheadline)
                        .foregroundStyle(selected ? InlyColor.accent : InlyColor.textSecondary)
                        .frame(width: Self.coverSide, height: Self.coverSide)
                }
            }
            .frame(width: InlySize.minTapHeight - InlySpacing.xxs, height: InlySize.minTapHeight - InlySpacing.xxs)
            .background(selected ? InlyColor.surfaceCard : Color.clear, in: Circle())
            .overlay(Circle().stroke(selected ? InlyColor.accent : InlyColor.surfaceCardStroke))
            .frame(minWidth: InlySize.minTapHeight, minHeight: InlySize.minTapHeight)
        }
        .buttonStyle(.plain)
        .accessibilityLabel(title)
        .accessibilityAddTraits(selected ? [.isButton, .isSelected] : .isButton)
    }

    /// Стикеры открытой вкладки: недавние или набор по порядку манифеста.
    private var shown: [ChatSticker] {
        switch tab {
        case .recent: return store.recent
        case .own: return store.own
        case .pack(let id): return store.packs.first { $0.id == id }?.stickers ?? []
        }
    }

    /// Сетка: сколько помещается ячеек (на телефоне — четыре); касание — отправка, у «Моих» первой — «плюс».
    private var grid: some View {
        LazyVGrid(columns: [GridItem(.adaptive(minimum: Self.cellSide), spacing: InlySpacing.xs)], spacing: InlySpacing.s) {
            if tab == .own { addCell }
            ForEach(shown, id: \.self) { sticker in
                Button { onSend(sticker) } label: {
                    StickerImage(sticker: sticker, store: store, side: Self.cellSide)
                }
                .buttonStyle(.plain)
                .accessibilityLabel(L10n.Chat.previewSticker(sticker.emoji))
                .contextMenu {
                    if sticker.isOwn {
                        Button(role: .destructive) { removing = sticker } label: {
                            Label(L10n.Chat.stickerOwnRemove, sova: InlySymbol.delete)
                        }
                    }
                }
            }
        }
    }

    /// «Плюс» первой ячейкой «Моих»: выбор фото.
    private var addCell: some View {
        PhotosPicker(selection: $item, matching: .images) {
            Image(sova: InlySymbol.newChat)
                .inlyFont(.headline)
                .foregroundStyle(InlyColor.accent)
                .frame(width: Self.cellSide, height: Self.cellSide)
                .background(InlyColor.surfaceCard, in: RoundedRectangle(cornerRadius: InlyRadius.cardCompact))
                .overlay(RoundedRectangle(cornerRadius: InlyRadius.cardCompact).stroke(InlyColor.surfaceCardStroke))
        }
        .buttonStyle(.plain)
        .accessibilityLabel(L10n.Chat.stickerOwnAdd)
        .accessibilityIdentifier("sticker.add")
    }

    /// Вкладка на открытии: недавние, а пустые — первый набор; выбранного набора больше нет — тоже первый.
    private func pickDefaultTab() {
        // Недавние есть — с них и начинаем.
        if !store.recent.isEmpty, case .pack(let id) = tab, !store.packs.contains(where: { $0.id == id }) {
            tab = .recent
            return
        }
        if store.recent.isEmpty {
            guard let first = store.packs.first else { return }
            tab = .pack(first.id)
        }
    }

    /// Язык названий наборов — язык интерфейса.
    private var language: String { Localizer.languageCode }
}
