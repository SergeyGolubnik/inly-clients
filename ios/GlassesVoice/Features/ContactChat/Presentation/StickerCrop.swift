//
//  StickerCrop.swift
//  Inly · Features · ContactChat
//
//  Что делает: кадр нового стикера (C-0126): форма, масштаб и сдвиг фото в квадратной рамке, в долях её стороны;
//  готовая картинка — PNG 512 px с прозрачностью.
//  Зачем: на экране и в готовой картинке кадр обязан совпасть, поэтому считается и рисуется в одном месте.
//  Связи: StickerEditorView; Android — StickerCrop.kt и StickerRender. WebP iOS не пишет, поэтому PNG (e2e.md).
//

import UIKit

/// Кадр стикера.
struct StickerCrop: Equatable {
    /// Форма.
    enum Shape: CaseIterable {
        /// Квадрат со скруглёнными углами, круг, всё фото (прозрачный фон остаётся).
        case square, circle, full
    }

    /// Масштаб сверх начального, 1…`maxZoom`.
    var zoom: CGFloat = 1
    /// Сдвиг центра фото вправо, доля стороны рамки.
    var x: CGFloat = 0
    /// Сдвиг вниз.
    var y: CGFloat = 0

    /// Самое большое увеличение.
    static let maxZoom: CGFloat = 5
    /// Сторона готовой картинки, px.
    static let side: CGFloat = 512
    /// Радиус углов квадрата, доля стороны.
    static let corner: CGFloat = 0.2
    /// Белая кромка вокруг квадрата и круга, как у базового набора.
    static let edge: CGFloat = 0.028
    /// Эмодзи на выбор: по нему стикер подписан в списке чатов.
    static let emoji = ["😀", "😂", "😍", "😎", "🥰", "😘", "🤗", "🤔", "😴", "😢", "😡", "😱",
                        "👍", "👋", "🙏", "💪", "❤️", "🔥", "🎉", "🌹", "🐱", "🐶", "☕", "🏠"]

    /// Прямоугольник фото в рамке, доли её стороны: квадрат и круг фото закрывает целиком, «Целиком» — вписывается.
    func rect(_ size: CGSize, _ shape: Shape) -> CGRect {
        let base = 1 / (shape == .full ? max(size.width, size.height) : min(size.width, size.height))
        let width = size.width * base * zoom, height = size.height * base * zoom
        return CGRect(x: (1 - width) / 2 + x, y: (1 - height) / 2 + y, width: width, height: height)
    }

    /// Новый кадр: масштаб в `zoomBy` раз и сдвиг; фото не уходит из рамки.
    func moved(dx: CGFloat = 0, dy: CGFloat = 0, zoomBy: CGFloat = 1, size: CGSize, shape: Shape) -> StickerCrop {
        var next = self
        next.zoom = min(max(zoom * zoomBy, 1), Self.maxZoom)
        // Сдвиг растёт вместе с масштабом: точка в центре рамки остаётся на месте.
        let grown = next.zoom / zoom
        let frame = next.rect(size, shape)
        let limitX = abs(frame.width - 1) / 2, limitY = abs(frame.height - 1) / 2
        next.x = min(max(x * grown + dx, -limitX), limitX)
        next.y = min(max(y * grown + dy, -limitY), limitY)
        return next
    }

    /// Рисует кадр в текущий контекст стороной `side`: белая кромка формы, внутри — фото.
    func draw(_ photo: UIImage, _ shape: Shape, side: CGFloat) {
        let part = rect(photo.size, shape)
        let target = CGRect(x: part.minX * side, y: part.minY * side, width: part.width * side, height: part.height * side)
        guard shape != .full, let context = UIGraphicsGetCurrentContext() else { return photo.draw(in: target) }
        let round = shape == .circle ? side / 2 : side * Self.corner
        let inset = side * Self.edge
        let all = CGRect(x: 0, y: 0, width: side, height: side)
        UIColor.white.setFill()
        UIBezierPath(roundedRect: all, cornerRadius: round).fill()
        context.saveGState()
        UIBezierPath(roundedRect: all.insetBy(dx: inset, dy: inset), cornerRadius: round - inset).addClip()
        photo.draw(in: target)
        context.restoreGState()
    }

    /// Готовая картинка: PNG 512 px, пёстрое фото крупнее предела протокола — 384 px; не вышло — nil.
    func png(_ photo: UIImage, _ shape: Shape) -> Data? {
        for side in [Self.side, 384] {
            let format = UIGraphicsImageRendererFormat()
            format.scale = 1
            format.opaque = false
            format.preferredRange = .standard
            let data = UIGraphicsImageRenderer(size: CGSize(width: side, height: side), format: format)
                .pngData { _ in draw(photo, shape, side: side) }
            if data.count <= ChatAttachment.maxStickerBytes { return data }
        }
        return nil
    }
}
