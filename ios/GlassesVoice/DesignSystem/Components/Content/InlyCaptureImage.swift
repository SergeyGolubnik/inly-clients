//
//  InlyCaptureImage.swift
//  Inly · Кит «Sova» · Компоненты (iOS) · Содержимое
//
//  Что делает: снимок камеры — вписан по ширине, не выше 220 pt, скругление 12, прижат влево.
//  Зачем: последний кадр, который ассистент отправил модели, в карточке «Снимок».
//  Связи: `InlySize.captureMaxHeight`, `InlyRadius.capture`; «Разговор» (фаза 4). Декодирование JPEG — не во вью
//  (баг инвентаря: сейчас `UIImage(data:)` в `body`), сюда приходит готовый `UIImage`.
//

import SwiftUI
import UIKit

/// Снимок камеры.
struct InlyCaptureImage: View {
    /// Готовое изображение.
    let image: UIImage

    /// Картинка с ограничением высоты и скруглением.
    var body: some View {
        Image(uiImage: image)
            .resizable()
            .scaledToFit()
            .frame(maxHeight: InlySize.captureMaxHeight)
            .clipShape(RoundedRectangle(cornerRadius: InlyRadius.capture))
            .frame(maxWidth: .infinity, alignment: .leading)
    }
}

#if DEBUG
#Preview("Снимок") {
    // Демо-кадр: системный символ, отрисованный в картинку 320 × 240 (без камеры и сети).
    let demo = UIGraphicsImageRenderer(size: CGSize(width: 320, height: 240)).image { context in
        UIColor.darkGray.setFill()
        context.fill(CGRect(x: 0, y: 0, width: 320, height: 240))
    }
    InlyCaptureImage(image: demo)
        .inlyCard()
        .inlyPreviewCanvas()
}
#endif
