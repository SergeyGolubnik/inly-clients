//
//  StickerPicture.swift
//  Inly · Services · Stickers
//
//  Что делает: тип и размеры картинки стикера (C-0126): WebP или PNG, сторона не больше 1024.
//  Зачем: свой стикер уходит вложением, а получателю размеры нужны до загрузки файла; чужое и кривое в «Мои» не попадает.
//  Связи: StickerStore; Android — StickerPicture в OwnStickers.kt; протокол — e2e.md § «Свой стикер».
//

import Foundation
import ImageIO
import UniformTypeIdentifiers

/// Описание картинки стикера.
struct StickerPicture: Equatable {
    /// `image/webp` или `image/png`.
    let mime: String
    /// Ширина, px.
    let width: Int
    /// Высота, px.
    let height: Int

    /// Наибольшая сторона принятой картинки: чужая сборка могла прислать крупнее 512.
    private static let maxSide = 1024

    /// Расширение файла.
    var fileExtension: String { mime == "image/png" ? "png" : "webp" }

    /// Описание по байтам; не WebP и не PNG, пустая или слишком большая — nil.
    init?(_ data: Data) {
        guard let source = CGImageSourceCreateWithData(data as CFData, nil),
              let type = CGImageSourceGetType(source) as String?,
              type == UTType.png.identifier || type == UTType.webP.identifier,
              let info = CGImageSourceCopyPropertiesAtIndex(source, 0, nil) as? [CFString: Any],
              let width = info[kCGImagePropertyPixelWidth] as? Int, let height = info[kCGImagePropertyPixelHeight] as? Int,
              (1...Self.maxSide).contains(width), (1...Self.maxSide).contains(height) else { return nil }
        mime = type == UTType.png.identifier ? "image/png" : "image/webp"
        self.width = width
        self.height = height
    }
}
