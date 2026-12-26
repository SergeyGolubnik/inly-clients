//
//  StickerEditorView.swift
//  Inly · Features · ContactChat
//
//  Что делает: новый стикер из фото (C-0126, ADR-115): рамка со сдвигом и масштабом, форма, эмодзи.
//  Зачем: свой стикер делается за три касания; фото никуда не уходит, пока стикер не отправлен.
//  Связи: StickerCrop (кадр и картинка), ChatStickerSheet (открывает); Android — ChatStickerEditor.kt.
//

import SwiftUI

/// Редактор нового стикера.
struct StickerEditorView: View {
    /// Выбранное фото (не крупнее 1600 px).
    let photo: UIImage
    /// Готовая картинка и эмодзи.
    let onSave: (Data, String) -> Void
    /// Отказ от нового стикера.
    let onCancel: () -> Void

    /// Кадр.
    @State private var crop = StickerCrop()
    /// Кадр в начале жеста.
    @State private var start: StickerCrop?
    /// Форма.
    @State private var shape = StickerCrop.Shape.square
    /// Эмодзи.
    @State private var emoji = StickerCrop.emoji[0]
    /// Сторона рамки на экране.
    @ScaledMetric private var side: CGFloat = 240

    /// Рамка, масштаб, форма, эмодзи и кнопка.
    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(spacing: InlySpacing.l) {
                    frame
                    InlyHintText(text: L10n.Chat.stickerOwnHint, alignment: .center)
                    // Ползунок — для тех, кому трудно жест двумя пальцами, и для VoiceOver.
                    Slider(value: zoom, in: 1...StickerCrop.maxZoom) { Text(L10n.Chat.stickerOwnZoom) }
                        .tint(InlyColor.accent)
                    Picker(L10n.Chat.stickerOwnShape, selection: $shape) {
                        Text(L10n.Chat.stickerOwnShapeSquare).tag(StickerCrop.Shape.square)
                        Text(L10n.Chat.stickerOwnShapeCircle).tag(StickerCrop.Shape.circle)
                        Text(L10n.Chat.stickerOwnShapeFull).tag(StickerCrop.Shape.full)
                    }
                    .pickerStyle(.segmented)
                    .onChange(of: shape) { crop = StickerCrop() }
                    emojiRow
                    Button(L10n.Chat.stickerOwnAdd) {
                        if let data = crop.png(photo, shape) { onSave(data, emoji) }
                    }
                    .buttonStyle(.inlyPrimary(.wide))
                    .accessibilityIdentifier("sticker.save")
                }
                .padding(InlySpacing.m)
            }
            .background(InlyColor.screenBackground)
            .navigationTitle(L10n.Chat.stickerOwnEditor)
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button(L10n.Common.actionCancel, action: onCancel) }
            }
        }
    }

    /// Рамка: рисуется тем же кодом, что и готовая картинка.
    private var frame: some View {
        let shown = min(side, 320)
        return Canvas { context, size in
            context.withCGContext { cg in
                UIGraphicsPushContext(cg)
                crop.draw(photo, shape, side: size.width)
                UIGraphicsPopContext()
            }
        }
        .frame(width: shown, height: shown)
        .background(InlyColor.surfaceCardStroke, in: RoundedRectangle(cornerRadius: InlyRadius.cardCompact))
        .clipShape(RoundedRectangle(cornerRadius: InlyRadius.cardCompact))
        .contentShape(Rectangle())
        .gesture(gesture(shown))
        .accessibilityElement()
        .accessibilityLabel(L10n.Chat.stickerOwnEditor)
        .accessibilityAddTraits(.isImage)
    }

    /// Сдвиг одним пальцем и масштаб двумя, вместе.
    private func gesture(_ side: CGFloat) -> some Gesture {
        SimultaneousGesture(DragGesture(minimumDistance: 1), MagnifyGesture())
            .onChanged { value in
                let from = start ?? crop
                start = from
                crop = from.moved(dx: (value.first?.translation.width ?? 0) / side, dy: (value.first?.translation.height ?? 0) / side,
                                  zoomBy: value.second?.magnification ?? 1, size: photo.size, shape: shape)
            }
            .onEnded { _ in start = nil }
    }

    /// Масштаб для ползунка.
    private var zoom: Binding<CGFloat> {
        Binding { crop.zoom } set: { crop = crop.moved(zoomBy: $0 / crop.zoom, size: photo.size, shape: shape) }
    }

    /// Ряд эмодзи: выбранное — с подложкой и обводкой.
    private var emojiRow: some View {
        VStack(alignment: .leading, spacing: InlySpacing.xs) {
            Text(L10n.Chat.stickerOwnEmoji)
                .inlyFont(.subheadlineEmphasized)
                .foregroundStyle(InlyColor.textPrimary)
            ScrollView(.horizontal) {
                HStack(spacing: InlySpacing.xxs) {
                    ForEach(StickerCrop.emoji, id: \.self) { value in
                        Button { emoji = value } label: {
                            Text(value)
                                .font(.title2)
                                .frame(width: InlySize.minTapHeight, height: InlySize.minTapHeight)
                                .background(value == emoji ? InlyColor.surfaceCard : Color.clear, in: Circle())
                                .overlay(Circle().stroke(value == emoji ? InlyColor.accent : Color.clear, lineWidth: 2))
                                // Нажимается весь круг, а не только сам значок.
                                .contentShape(Circle())
                        }
                        .buttonStyle(.plain)
                        .accessibilityAddTraits(value == emoji ? .isSelected : [])
                    }
                }
                .padding(2)
            }
            .scrollIndicators(.hidden)
        }
    }
}
