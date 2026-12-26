//
//  StickerImage.swift
//  Inly · Экран контакта · Подвью
//
//  Что делает: картинка стикера с устройства (C-0072): WebP из StickerStore (`STICKER_PACK/<id>.webp`), а пока её
//  нет — крупный эмодзи по центру; набора нет на телефоне — просит хранилище докачать его целиком и перечитывает.
//  Зачем: один вид картинки и в ленте, и в листе выбора: файл не ходит по сети с сообщением (ADR-079).
//  Связи: StickerStore, ChatSticker, ChatStickerSheet, ChatMessageView.
//

import SwiftUI
import UIKit

/// Картинка стикера; пока файла нет — эмодзи.
struct StickerImage: View {
    /// Стикер для показа.
    let sticker: ChatSticker
    /// Наборы на устройстве.
    @ObservedObject var store: StickerStore
    /// Сторона картинки (pt).
    var side: CGFloat

    /// Прочитанная картинка; nil — файла ещё нет (эмодзи).
    @State private var image: UIImage?

    /// Картинка или эмодзи-запасной.
    var body: some View {
        Group {
            if let image {
                Image(uiImage: image)
                    .resizable()
                    .scaledToFit()
                    .frame(width: side, height: side)
            } else {
                Text(sticker.emoji)
                    .font(.system(size: side * Self.emojiScale))
                    .frame(width: side, height: side)
            }
        }
        .accessibilityLabel(L10n.Chat.previewSticker(sticker.emoji))
        .task(id: sticker.pack) { await load() }
    }

    /// Эмодзи запасного вида — доля стороны картинки.
    private static let emojiScale: CGFloat = 0.6

    /// Читает файл; набора нет — докачивает его целиком и читает снова.
    private func load() async {
        read()
        guard image == nil else { return }
        if await store.ensure(sticker.pack) { read() }
    }

    /// Перечитывает картинку из хранилища (WebP читается системным декодером, iOS 14+).
    private func read() {
        image = store.image(sticker).flatMap(UIImage.init(data:))
    }
}
