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
        /// Набор по id.
        case pack(String)
    }

    /// Открытая вкладка.
    @State private var tab: Tab = .recent

    /// Сторона стикера в сетке (pt).
    private static let cellSide: CGFloat = 72
    /// Сторона обложки вкладки (pt).
    private static let coverSide: CGFloat = 32

    /// Вкладки над сеткой, сетка стикеров под ними.
    var body: some View {
        VStack(spacing: InlySpacing.s) {
            tabs
            ScrollView {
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
    }

    /// Ряд вкладок: обложки наборов и часы «Недавних».
    private var tabs: some View {
        ScrollView(.horizontal) {
            HStack(spacing: InlySpacing.xs) {
                if !store.recent.isEmpty {
                    tabButton(.recent, title: L10n.Chat.stickerRecent, cover: nil)
                }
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
    private func tabButton(_ value: Tab, title: String, cover: ChatSticker?) -> some View {
        let selected = tab == value
        return Button { tab = value } label: {
            Group {
                if let cover {
                    StickerImage(sticker: cover, store: store, side: Self.coverSide)
                } else {
                    Image(sova: InlySymbol.retention)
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
        case .pack(let id): return store.packs.first { $0.id == id }?.stickers ?? []
        }
    }

    /// Сетка 4 в ряд: касание — отправка.
    private var grid: some View {
        LazyVGrid(columns: Array(repeating: GridItem(.flexible(), spacing: InlySpacing.xs), count: 4),
                  spacing: InlySpacing.xs) {
            ForEach(shown, id: \.self) { sticker in
                Button { onSend(sticker) } label: {
                    StickerImage(sticker: sticker, store: store, side: Self.cellSide)
                }
                .buttonStyle(.plain)
                .accessibilityLabel(sticker.emoji)
            }
        }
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
